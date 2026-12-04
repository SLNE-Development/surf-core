package dev.slne.surf.core.api.join

import net.kyori.adventure.text.Component
import java.util.*

/**
 * One condition a player has to meet to join, see [JoinRequirements].
 *
 * Built in: `maintenance` (Velocity), `discord-link`, `whitelist` and `restart` (Paper) and
 * `max-players` (Paper and Minestom). Other plugins can register their own.
 */
public fun interface JoinRequirement {
    /**
     * Checks [attempt]. Returns `null` when the player may join, otherwise the reason they are
     * refused (shown as the kick or disconnect message).
     */
    public suspend fun check(attempt: JoinAttempt): Component?
}

/**
 * A player who is about to join.
 *
 * On the proxy, [server] is `null` for the network login and the name of the target backend for a
 * server connection (initial server or switch). On a backend server, it is always the local server.
 */
public interface JoinAttempt {
    public val uuid: UUID
    public val name: String
    public val server: String?

    /** Whether the player has [permission], also while they are not online yet. */
    public suspend fun hasPermission(permission: String): Boolean
}

/** A refused join: the requirement [requirementId] refused it with [reason]. */
public data class JoinDenial(val requirementId: String, val reason: Component)
