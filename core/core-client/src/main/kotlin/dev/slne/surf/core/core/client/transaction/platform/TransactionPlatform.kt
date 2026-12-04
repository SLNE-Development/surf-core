package dev.slne.surf.core.core.client.transaction.platform

import dev.slne.surf.api.core.util.requiredService
import net.kyori.adventure.audience.Audience
import java.util.UUID

/**
 * The handful of server-specific operations the platform-neutral client code depends on.
 */
interface TransactionPlatform {

    /**
     * Whether this platform tells players about payments and admin changes. A player is online on
     * a proxy and a backend at once, so only the backends (which can also play the sound) do.
     */
    val deliversNotifications: Boolean get() = true

    /**
     * Runs [block] for the player [uuid] belongs to, on whichever context that platform requires
     * for sending them messages, and does nothing when they are not online.
     */
    fun withOnlinePlayer(uuid: UUID, block: suspend (Audience) -> Unit)
}

val transactionPlatform: TransactionPlatform get() = instance

private val instance = requiredService<TransactionPlatform>()
