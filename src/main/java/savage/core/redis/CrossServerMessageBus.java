package savage.core.redis;

import java.util.function.BiConsumer;

/**
 * Interface for publishing and subscribing to cross-server messages.
 * Messages include the source serverId to prevent self-processing.
 */
public interface CrossServerMessageBus {

    /**
     * Publishes a message to all other servers on the specified channel.
     * The message is automatically wrapped with the source serverId.
     * @param channel the channel to publish on.
     * @param payload the message content (JSON recommended).
     */
    void publish(String channel, String payload);

    /**
     * Subscribes to messages on the specified channel.
     * Messages from our own server are automatically filtered out.
     * @param channel the channel to listen on.
     * @param handler the callback for received messages, receiving (channel, rawMessage).
     */
    void subscribe(String channel, BiConsumer<String, String> handler);
}
