package savage.core.redis;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.lettuce.core.RedisClient;
import io.lettuce.core.SetArgs;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.pubsub.RedisPubSubListener;
import io.lettuce.core.pubsub.StatefulRedisPubSubConnection;
import io.lettuce.core.api.sync.RedisCommands;
import savage.core.config.ServerConfig;
import savage.core.SavsCore;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

public class RedisManager implements CrossServerMessageBus {
    private static final Gson GSON = new Gson();
    private final ServerConfig config;
    private final String serverId;
    private RedisClient redisClient;
    private StatefulRedisConnection<String, String> connection;
    private StatefulRedisPubSubConnection<String, String> pubSubConnection;

    private final Map<String, BiConsumer<String, String>> channelListeners = new ConcurrentHashMap<>();

    public RedisManager(ServerConfig config, String serverId) {
        this.config = config;
        this.serverId = serverId;
    }

    public void connect() {
        if (redisClient != null) return;

        try {
            io.lettuce.core.RedisURI uri = config.redis.toLettuceUri();
            uri.setTimeout(java.time.Duration.ofSeconds(10));

            this.redisClient = RedisClient.create(uri);
            this.redisClient.setOptions(io.lettuce.core.ClientOptions.builder()
                    .autoReconnect(true)
                    .pingBeforeActivateConnection(true)
                    .build());

            this.connection = redisClient.connect();
            this.pubSubConnection = redisClient.connectPubSub();

            pubSubConnection.addListener(new RedisPubSubListener<>() {
                @Override
                public void message(String channel, String message) {
                    try {
                        JsonObject envelope = JsonParser.parseString(message).getAsJsonObject();
                        String sourceId = envelope.get("source").getAsString();
                        if (serverId.equals(sourceId)) return;

                        String payload = envelope.get("payload").getAsString();
                        BiConsumer<String, String> listener = channelListeners.get(channel);
                        if (listener != null) {
                            listener.accept(channel, payload);
                        }
                    } catch (Exception e) {
                        SavsCore.LOGGER.error("Failed to parse cross-server message: {}", e.getMessage());
                    }
                }

                @Override public void message(String pattern, String channel, String message) {}
                @Override public void subscribed(String channel, long count) {}
                @Override public void psubscribed(String pattern, long count) {}
                @Override public void unsubscribed(String channel, long count) {}
                @Override public void punsubscribed(String pattern, long count) {}
            });

            // Resubscribe all existing listeners (Handles subscriptions made before connection)
            if (!channelListeners.isEmpty()) {
                String[] channels = channelListeners.keySet().toArray(new String[0]);
                pubSubConnection.sync().subscribe(channels);
                SavsCore.LOGGER.info("Resubscribed to {} channels.", channels.length);
            }

            SavsCore.LOGGER.info("Successfully connected to Redis: {}:{}", config.redis.host, config.redis.port);
            startHeartbeat();
        } catch (Exception e) {
            SavsCore.LOGGER.error("Failed to connect to Redis: {}", e.getMessage());
        }
    }

    // --- Distributed Heartbeat ---
    
    private void startHeartbeat() {
        SavsCore.getInstance().getAsyncExecutor().submit(() -> {
            while (isConnected()) {
                try {
                    JsonObject serverInfo = new JsonObject();
                    serverInfo.addProperty("id", serverId);
                    serverInfo.addProperty("address", config.identity.address);
                    serverInfo.addProperty("lastSeen", System.currentTimeMillis());

                    sync().setex("savs:nodes:" + serverId, 15, GSON.toJson(serverInfo));
                    Thread.sleep(5000); 
                } catch (InterruptedException e) {
                    break;
                } catch (Exception e) {
                    SavsCore.LOGGER.warn("Heartbeat update failed: {}", e.getMessage());
                }
            }
        });
    }

    /**
     * @param targetServerId The ID of the server to look up.
     * @return The "host:port" address derived from the registry, or null if not online.
     */
    public String getServerAddress(String targetServerId) {
        if (!isConnected()) return null;
        String data = sync().get("savs:nodes:" + targetServerId);
        if (data == null) return null;
        try {
            return JsonParser.parseString(data).getAsJsonObject().get("address").getAsString();
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Scans for all currently online server nodes.
     * @return Map of serverId -> address
     */
    public java.util.Map<String, String> getAllNodes() {
        if (!isConnected()) return java.util.Collections.emptyMap();
        java.util.Map<String, String> nodes = new java.util.HashMap<>();
        
        java.util.List<String> keys = sync().keys("savs:nodes:*");
        for (String key : keys) {
            String serverId = key.replace("savs:nodes:", "");
            String address = getServerAddress(serverId);
            if (address != null) nodes.put(serverId, address);
        }
        return nodes;
    }

    // --- Distributed Locking ---

    public boolean acquireLock(String lockKey, long seconds) {
        if (!isConnected()) return false;
        String result = sync().set("savs:lock:" + lockKey, serverId, SetArgs.Builder.nx().ex(seconds));
        return "OK".equalsIgnoreCase(result);
    }

    public void releaseLock(String lockKey) {
        if (!isConnected()) return;
        String currentOwner = sync().get("savs:lock:" + lockKey);
        if (serverId.equals(currentOwner)) {
            sync().del("savs:lock:" + lockKey);
        }
    }

    // --- Player Tracking ---

    public void updatePlayerLocation(UUID uuid) {
        if (!isConnected()) return;
        sync().hset("savs:players:locations", uuid.toString(), serverId);
    }

    public void removePlayerLocation(UUID uuid) {
        if (!isConnected()) return;
        sync().hdel("savs:players:locations", uuid.toString());
    }

    public String getPlayerLocation(UUID uuid) {
        if (!isConnected()) return null;
        return sync().hget("savs:players:locations", uuid.toString());
    }

    // --- Original Bus & Connection Core ---

    @Override
    public void publish(String channel, String payload) {
        if (!isConnected()) return;
        JsonObject envelope = new JsonObject();
        envelope.addProperty("source", serverId);
        envelope.addProperty("payload", payload);
        connection.async().publish(channel, GSON.toJson(envelope));
    }

    @Override
    public void subscribe(String channel, BiConsumer<String, String> handler) {
        channelListeners.put(channel, handler);
        // If already connected, subscribe immediately. If not, connect() will handle it later.
        if (isConnected() && pubSubConnection != null) {
            pubSubConnection.sync().subscribe(channel);
        }
    }

    public void unsubscribe(String channel) {
        channelListeners.remove(channel);
        if (isConnected() && pubSubConnection != null) {
            pubSubConnection.sync().unsubscribe(channel);
        }
    }

    public RedisCommands<String, String> sync() {
        return connection.sync();
    }

    public boolean isConnected() {
        return connection != null && connection.isOpen();
    }

    public void disconnect() {
        if (pubSubConnection != null) pubSubConnection.close();
        if (connection != null) connection.close();
        if (redisClient != null) redisClient.shutdown();
        SavsCore.LOGGER.info("Redis connection closed.");
    }
}
