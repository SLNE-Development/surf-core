package dev.slne.surf.core.api.chat.message.redirector

import dev.slne.surf.core.api.chat.message.MessageData
import net.kyori.adventure.chat.SignedMessage

/**
 * Receives every public chat message sent on this server, e.g. to mirror it to Discord. Register
 * it with `SurfChatApi.registerMessageRedirector`.
 *
 * Called in a background coroutine (I/O dispatcher) after the post processors ran, once per
 * message; it may suspend. Redirectors run one after another; an exception from one is not
 * caught for the others, so catch your own.
 */
public fun interface MessageRedirector {
    /** Handles [signedMessage] with its processed [messageData]. */
    public suspend fun redirectMessage(signedMessage: SignedMessage, messageData: MessageData)
}
