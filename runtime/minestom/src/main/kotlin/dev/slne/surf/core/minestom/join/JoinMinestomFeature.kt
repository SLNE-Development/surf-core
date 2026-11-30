package dev.slne.surf.core.minestom.join

import dev.slne.surf.api.minestom.extension.ConnectionManager
import dev.slne.surf.api.minestom.player.PlayerLimit
import dev.slne.surf.core.api.join.JoinRequirements
import dev.slne.surf.core.core.client.join.BackendJoinChecks
import dev.slne.surf.core.core.client.join.MaxPlayersRequirement
import dev.slne.surf.core.minestom.MinestomFeature

/**
 * The join gates of this Minestom server ([JoinRequirements]): answers the proxy's join checks
 * for this server; players the proxy did not check are checked on their first configuration
 * ([dev.slne.surf.core.minestom.player.MinestomPlayerConnectListener]). Built in: `max-players`.
 */
object JoinMinestomFeature : MinestomFeature {
    override val id = "join"

    override suspend fun onLoad() {
        BackendJoinChecks.register()

        JoinRequirements.register(
            MaxPlayersRequirement.ID,
            MaxPlayersRequirement(
                onlinePlayers = { ConnectionManager.onlinePlayers.size },
                maxPlayers = { PlayerLimit.maxPlayers ?: 0 },
            ),
        )
    }

    override suspend fun onDisable() {
        JoinRequirements.unregister(MaxPlayersRequirement.ID)
    }
}
