package dev.slne.surf.core.minestom.playtime

import dev.slne.surf.api.minestom.coroutine.minestomAsyncScope
import dev.slne.surf.core.core.client.playtime.PlaytimeTasks
import dev.slne.surf.core.core.client.playtime.config.PlaytimeConfigManager
import dev.slne.surf.core.core.client.playtime.session.endPlaytimeSessions
import dev.slne.surf.core.core.client.playtime.session.handlePlaytimeJoin
import dev.slne.surf.core.core.client.playtime.session.invalidatePlaytimeCaches
import dev.slne.surf.core.core.client.playtime.session.startPlaytimeSession
import dev.slne.surf.core.minestom.MinestomFeature
import dev.slne.surf.core.minestom.SurfCoreMinestomPlugin
import dev.slne.surf.core.minestom.playtime.command.playtimeAdminActions
import dev.slne.surf.core.minestom.playtime.command.playtimeCommand
import dev.slne.surf.core.minestom.playtime.listener.PlayerAfkListener
import kotlinx.coroutines.launch
import net.minestom.server.entity.Player

object PlaytimeMinestomFeature : MinestomFeature {
    override val id = "playtime"

    override suspend fun onLoad() {
        PlaytimeConfigManager.load(dataDirectory)
    }

    override suspend fun onEnable() {
        // Once Redis is connected, as on Paper (the tasks flush to the network).
        PlaytimeTasks.start(minestomAsyncScope)
        playtimeCommand()

        PlayerAfkListener.register(SurfCoreMinestomPlugin.eventNode)
    }

    override suspend fun onDisable() {
        PlaytimeTasks.stop()
    }

    override fun adminActions() = playtimeAdminActions()

    override fun onPlayerJoin(player: Player) {
        startPlaytimeSession(player.uuid)

        minestomAsyncScope.launch {
            handlePlaytimeJoin(player.uuid, player)
        }
    }

    override fun onPlayerQuit(player: Player) {
        val playerUuid = player.uuid
        invalidatePlaytimeCaches(playerUuid)

        minestomAsyncScope.launch {
            endPlaytimeSessions(playerUuid)
        }
    }
}
