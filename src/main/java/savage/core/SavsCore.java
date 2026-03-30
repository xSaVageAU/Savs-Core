package savage.core;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import savage.core.commands.CoreCommands;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import savage.core.cache.CacheManager;
import savage.core.config.ConfigManager;
import savage.core.database.DatabaseManager;
import savage.core.identity.ServerIdentity;
import savage.core.player.PlayerListener;
import savage.core.redis.RedisManager;
import savage.core.util.AsyncExecutor;

public class SavsCore implements ModInitializer {
    public static final String MOD_ID = "savs-core";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static SavsCore instance;
    private AsyncExecutor asyncExecutor;
    private ConfigManager configManager;
    private ServerIdentity serverIdentity;
    private DatabaseManager databaseManager;
    private RedisManager redisManager;
    private CacheManager cacheManager;

    @Override
    public void onInitialize() {
        instance = this;

        // 1. Initialize Thread Pool
        this.asyncExecutor = new AsyncExecutor();

        // 2. Initialize Config
        this.configManager = new ConfigManager();
        this.configManager.load();
        this.serverIdentity = new ServerIdentity(configManager.getConfig());

        // 3. Initialize Managers
        this.databaseManager = new DatabaseManager(configManager.getConfig());
        this.redisManager = new RedisManager(configManager.getConfig(), serverIdentity.getServerId());
        this.cacheManager = new CacheManager();

        // 4. Register Lifecycle Events
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            LOGGER.info("Starting Savs Core Infrastructure...");
            databaseManager.connect();
            redisManager.connect();
            
            // Register player tracking
            PlayerListener.register();
        });

        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            LOGGER.info("Stopping Savs Core Infrastructure...");
            databaseManager.disconnect();
            redisManager.disconnect();
            asyncExecutor.shutdown();
        });

        // 5. Register Debug Commands
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            CoreCommands.register(dispatcher);
        });

        LOGGER.info("Savs Core initialized for server node: {}", serverIdentity.getServerId());
    }

    public static SavsCore getInstance() {
        return instance;
    }

    public AsyncExecutor getAsyncExecutor() {
        return asyncExecutor;
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public ServerIdentity getServerIdentity() {
        return serverIdentity;
    }

    public DatabaseManager getDatabaseManager() {
        return databaseManager;
    }

    public RedisManager getRedisManager() {
        return redisManager;
    }

    public CacheManager getCacheManager() {
        return cacheManager;
    }
}