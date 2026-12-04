package dev.slne.surf.core.core.client.join

import dev.slne.surf.core.api.join.JoinAttempt
import dev.slne.surf.core.api.join.JoinRequirement
import dev.slne.surf.core.api.join.JoinRequirements
import dev.slne.surf.core.core.common.permission.CorePermissions
import net.kyori.adventure.text.Component

/**
 * The `max-players` join gate of a backend: refuses players while the server is full, except
 * holders of [CorePermissions.Player.BYPASS_MAX_PLAYERS]. Replaces the platforms' own full-server
 * checks (Paper's `PlayerServerFullCheckEvent`, Minestom's `AsyncPlayerCountEvent`), which always
 * allow now. Places promised to players on their way here count as taken
 * ([BackendJoinChecks.pendingArrivals]).
 */
class MaxPlayersRequirement(
    private val onlinePlayers: () -> Int,
    private val maxPlayers: () -> Int,
    /** Players allowed in by the proxy that have not arrived yet; they hold their places. */
    private val pendingArrivals: () -> Int = BackendJoinChecks::pendingArrivals,
) : JoinRequirement {
    override suspend fun check(attempt: JoinAttempt): Component? {
        if (hasRoom(pendingArrivals()) || mayBypass(attempt)) {
            return null
        }

        return serverFull(attempt.language())
    }

    /** Whether a place is free while [pending] players are on their way here. Does not block. */
    fun hasRoom(pending: Int): Boolean {
        val max = maxPlayers()
        return max <= 0 || onlinePlayers() + pending < max
    }

    /** Whether [attempt] may join even a full server. */
    suspend fun mayBypass(attempt: JoinAttempt): Boolean =
        attempt.hasPermission(CorePermissions.Player.BYPASS_MAX_PLAYERS)

    companion object {
        const val ID = "max-players"

        /**
         * The gate registered by [register], for [BackendJoinChecks]: it counts the free places
         * again in the same step as it reserves one.
         */
        @Volatile
        var registered: MaxPlayersRequirement? = null
            private set

        /** Registers the `max-players` gate of this backend as [ID]. */
        fun register(onlinePlayers: () -> Int, maxPlayers: () -> Int) {
            val requirement = MaxPlayersRequirement(onlinePlayers, maxPlayers)
            JoinRequirements.register(ID, requirement)
            registered = requirement
        }

        fun unregister() {
            registered = null
            JoinRequirements.unregister(ID)
        }

        /** The refusal while the server is full, in [language]. */
        fun serverFull(language: String) =
            translatedDisconnectMessage(language, "join.max-players.title", "join.max-players.reason")
    }
}
