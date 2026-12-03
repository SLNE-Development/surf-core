package dev.slne.surf.core.velocity.transfer

import dev.slne.surf.core.api.join.JoinDenial
import java.util.*
import java.util.concurrent.ConcurrentHashMap

/**
 * Carries the refusal of a join gate from [dev.slne.surf.core.velocity.join.VelocityJoinFeature]
 * to the connection request that caused it.
 *
 * Velocity reports a connection cancelled in `ServerPreConnectEvent` only as `CONNECTION_CANCELLED`,
 * without a reason. [track] opens a slot for one player and server while a request of surf-core
 * ([connectAwaiting]) runs; the join gate fills it ([recordDenial]). Refusals of connections nobody
 * tracks (a player's own `/server`) are not stored, so they are never attributed to a later
 * request.
 */
object ServerConnectDenials {
    private class Pending(val server: String, val quiet: Boolean) {
        @Volatile
        var denial: JoinDenial? = null
    }

    private val pending = ConcurrentHashMap<UUID, Pending>()

    /**
     * Runs [block] (the connection of [uuid] to [server]) and returns its result together with the
     * refusal a join gate recorded meanwhile.
     *
     * @param quiet the requester tells the player about a refusal itself
     */
    suspend fun <T> track(uuid: UUID, server: String, quiet: Boolean, block: suspend () -> T): Pair<T, JoinDenial?> {
        val slot = Pending(server, quiet)
        pending[uuid] = slot
        try {
            val result = block()
            return result to slot.denial
        } finally {
            pending.remove(uuid, slot)
        }
    }

    /**
     * Records that a join gate refused [uuid] the connection to [server].
     *
     * @return whether the requester reports the refusal itself, so the gate must not message the
     *   player
     */
    fun recordDenial(uuid: UUID, server: String, denial: JoinDenial): Boolean {
        val slot = pending[uuid]?.takeIf { it.server.equals(server, ignoreCase = true) } ?: return false
        slot.denial = denial
        return slot.quiet
    }
}
