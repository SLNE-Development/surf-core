package dev.slne.surf.core.core.client.join

import dev.slne.surf.core.api.join.JoinAttempt
import dev.slne.surf.core.api.join.JoinRequirement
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
        val max = maxPlayers()
        if (max <= 0 || onlinePlayers() + pendingArrivals() < max) {
            return null
        }

        if (attempt.hasPermission(CorePermissions.Player.BYPASS_MAX_PLAYERS)) {
            return null
        }

        return serverFull(attempt.language())
    }

    companion object {
        const val ID = "max-players"

        /** The refusal while the server is full, in [language]. */
        fun serverFull(language: String) =
            translatedDisconnectMessage(language, "join.max-players.title", "join.max-players.reason")
    }
}
