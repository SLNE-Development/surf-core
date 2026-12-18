package dev.slne.surf.core.velocity.player

import com.velocitypowered.api.proxy.Player
import dev.slne.surf.core.core.common.player.PlayerSession
import java.util.*
import java.util.concurrent.ConcurrentHashMap

/**
 * The [PlayerSession] this proxy opened for each connected Velocity player, keyed by the player
 * object itself so a reconnect (a new [Player] with the same uuid) never touches the old session.
 */
object VelocityPlayerSessionRegistry {

    private val sessions = ConcurrentHashMap<PlayerKey, PlayerSession>()

    fun register(
        player: Player,
        session: PlayerSession,
    ) {
        sessions[PlayerKey(player)] = session
    }

    operator fun get(player: Player): PlayerSession? {
        return sessions[PlayerKey(player)]
    }

    fun replace(
        player: Player,
        expected: PlayerSession,
        updated: PlayerSession,
    ): Boolean {
        return sessions.replace(
            PlayerKey(player),
            expected,
            updated,
        )
    }

    /** Every session this proxy opened and has not closed, logins in progress included. */
    fun all(): List<PlayerSession> = sessions.values.toList()

    fun remove(player: Player): PlayerSession? {
        return sessions.remove(PlayerKey(player))
    }

    /** The ids of the sessions whose connection is still open, including logins in progress. */
    fun activeSessionIds(): Set<UUID> =
        sessions.entries.filter { it.key.player.isActive }.mapTo(hashSetOf()) { it.value.sessionId }

    private class PlayerKey(
        val player: Player,
    ) {
        override fun equals(other: Any?): Boolean {
            return other is PlayerKey && player === other.player
        }

        override fun hashCode(): Int {
            return System.identityHashCode(player)
        }
    }
}
