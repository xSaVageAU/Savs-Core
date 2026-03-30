package savage.core.player;

import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import savage.core.SavsCore;

import java.util.UUID;

/**
 * Handles automatic updates to the global player location registry when
 * players join or quit individual server nodes.
 */
public class PlayerListener {

    public static void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            UUID uuid = handler.getPlayer().getUUID();
            SavsCore.getInstance().getRedisManager().updatePlayerLocation(uuid);
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID uuid = handler.getPlayer().getUUID();
            SavsCore.getInstance().getRedisManager().removePlayerLocation(uuid);
        });
    }
}
