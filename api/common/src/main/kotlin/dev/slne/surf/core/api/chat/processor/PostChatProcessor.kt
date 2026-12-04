package dev.slne.surf.core.api.chat.processor

import dev.slne.surf.core.api.chat.message.MessageContext

/**
 * A step that runs after a message was delivered (logging, moderation, spying). Register it with
 * `SurfChatApi.registerChatProcessor`.
 *
 * Called in a background coroutine (I/O dispatcher) once per message sent on this server, after
 * every other plugin had its say, with the final cancel state; post processors run one after
 * another in registration order. It may suspend and talk to the network. An exception is logged
 * and does not stop the other post processors.
 */
public fun interface PostChatProcessor {
    /** Handles the delivered message of [messageContext]; changes to the context have no effect. */
    public suspend fun process(messageContext: MessageContext)
}
