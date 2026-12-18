package dev.slne.surf.core.core.client.chat.message

import dev.slne.surf.core.api.chat.message.redirector.MessageRedirector
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The redirectors every chat message sent on this server is passed to.
 */
object MessageRedirectorRegistry {
    val redirectors = CopyOnWriteArrayList<MessageRedirector>()

    fun clear() {
        redirectors.clear()
    }

    fun register(redirector: MessageRedirector) {
        redirectors.add(redirector)
    }

    /** Removes [redirector] (by identity); whether it was registered. */
    fun unregister(redirector: MessageRedirector): Boolean = redirectors.removeIf { it === redirector }
}
