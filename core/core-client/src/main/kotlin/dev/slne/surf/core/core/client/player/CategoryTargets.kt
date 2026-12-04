package dev.slne.surf.core.core.client.player

import dev.slne.surf.core.api.server.SurfServer

/** The choice behind `SurfPresenceApi.sendToCategory`, without side effects (tested on its own). */
object CategoryTargets {
    /**
     * The server of [candidates] to send a player to: among the joinable ones (state `RUNNING`)
     * the one with the fewest players ([playerCount] by server name) that still has a free slot,
     * otherwise the joinable one with the fewest players (its join requirements then decide, e.g.
     * a bypass of the player limit). `null` when none is joinable. Ties go to the smaller name, so
     * the choice is stable.
     */
    fun pick(candidates: Collection<SurfServer>, playerCount: (String) -> Int): SurfServer? {
        val joinable = candidates.filter { it.isJoinable }
            .sortedWith(compareBy<SurfServer> { playerCount(it.name) }.thenBy { it.name })
        return joinable.firstOrNull { playerCount(it.name) < it.maxPlayers } ?: joinable.firstOrNull()
    }
}
