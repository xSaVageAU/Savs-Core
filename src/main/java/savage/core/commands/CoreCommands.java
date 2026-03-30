package savage.core.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.Permissions;
import savage.core.SavsCore;
import savage.core.redis.RedisManager;

public class CoreCommands {

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        // Automatically listen for debug pings on all nodes
        SavsCore.getInstance().getRedisManager().subscribe("savs:debug", (channel, message) -> {
            SavsCore.LOGGER.info("§b[Redis Debug] Incoming Message: §f{}", message);
        });

        dispatcher.register(Commands.literal("savscore")
            .requires(source -> source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) // Level 2 check
            
            // Check All Server Nodes in the cluster
            .then(Commands.literal("nodes")
                .executes(context -> {
                    RedisManager redis = SavsCore.getInstance().getRedisManager();
                    String selfId = SavsCore.getInstance().getServerIdentity().getServerId();
                    
                    context.getSource().sendSystemMessage(Component.literal("§6--- Discovering Network Nodes ---"));
                    
                    java.util.Map<String, String> nodes = redis.getAllNodes();
                    if (nodes.isEmpty()) {
                        context.getSource().sendFailure(Component.literal("§cNo active server nodes discovered in Redis!"));
                        return 0;
                    }

                    nodes.forEach((id, address) -> {
                        String prefix = id.equals(selfId) ? "§a[Self]§r " : "§7[Remote]§r ";
                        context.getSource().sendSystemMessage(Component.literal(prefix + "§e" + id + " §f-> §7" + address));
                    });
                    
                    return 1;
                }))
            
            // Test Distributed Locking
            .then(Commands.literal("lock")
                .then(Commands.argument("id", StringArgumentType.string())
                    .executes(context -> {
                        String lockId = StringArgumentType.getString(context, "id");
                        RedisManager redis = SavsCore.getInstance().getRedisManager();
                        
                        boolean success = redis.acquireLock(lockId, 10);
                        if (success) {
                            context.getSource().sendSystemMessage(Component.literal("§aSuccessfully acquired network lock: §f" + lockId + " §7(10s)"));
                        } else {
                            context.getSource().sendFailure(Component.literal("§cFailed to acquire lock: §f" + lockId + " §7(Already held by another node?)"));
                        }
                        return 1;
                    })))

            // Test Redis Messaging
            .then(Commands.literal("redis")
                 .executes(context -> {
                    RedisManager redis = SavsCore.getInstance().getRedisManager();
                    if (!redis.isConnected()) {
                        context.getSource().sendFailure(Component.literal("§cRedis is not connected!"));
                        return 0;
                    }
                    redis.publish("savs:debug", "Remote Ping!");
                    context.getSource().sendSystemMessage(Component.literal("§aTest message published to 'savs:debug'. Check console."));
                    return 1;
                }))

            // Test SQL Connection
            .then(Commands.literal("sql")
                .executes(context -> {
                    boolean healthy = SavsCore.getInstance().getDatabaseManager().isConnected();
                    if (healthy) {
                        context.getSource().sendSystemMessage(Component.literal("§aDatabase pool is healthy: §7" + 
                                SavsCore.getInstance().getConfigManager().getConfig().database.host));
                    } else {
                        context.getSource().sendFailure(Component.literal("§cDatabase pool is disconnected or offline!"));
                    }
                    return 1;
                }))
        );
    }
}
