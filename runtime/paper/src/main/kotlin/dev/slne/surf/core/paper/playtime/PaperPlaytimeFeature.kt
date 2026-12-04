package dev.slne.surf.core.paper.playtime

import dev.slne.surf.core.paper.coroutine.launchIo
import com.github.shynixn.mccoroutine.folia.scope
import dev.slne.surf.api.paper.event.register
import dev.slne.surf.core.core.client.playtime.PlaytimeTasks
import dev.slne.surf.core.core.client.playtime.config.PlaytimeConfigManager
import dev.slne.surf.core.core.client.playtime.session.endPlaytimeSessions
import dev.slne.surf.core.core.client.playtime.session.handlePlaytimeJoin
import dev.slne.surf.core.core.client.playtime.session.invalidatePlaytimeCaches
import dev.slne.surf.core.core.client.playtime.session.startPlaytimeSession
import dev.slne.surf.core.paper.PaperFeature
import dev.slne.surf.core.paper.playtime.command.playtimeAdminActions
import dev.slne.surf.core.paper.playtime.command.playtimeCommand
import dev.slne.surf.core.paper.playtime.listener.PlaytimeListener
import dev.slne.surf.core.paper.plugin
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent

object PaperPlaytimeFeature : PaperFeature {
    override val name = "playtime"

    override suspend fun onLoad() {
        PlaytimeConfigManager.load(dataPath)
    }

    override suspend fun onEnable() {
        PlaytimeListener.register()
        PlaytimeTasks.start(plugin.scope)

        playtimeCommand()
    }

    override suspend fun onDisable() {
        PlaytimeTasks.stop()
    }

    /** Opens the playtime session of the joining player. */
    override fun onPlayerJoin(event: PlayerJoinEvent) {
        val player = event.player
        startPlaytimeSession(player.uniqueId)

        plugin.launchIo {
            handlePlaytimeJoin(player.uniqueId, player)
        }
    }

    /** Closes the playtime sessions of the leaving player. */
    override fun onPlayerQuit(event: PlayerQuitEvent) {
        val playerUuid = event.player.uniqueId
        invalidatePlaytimeCaches(playerUuid)

        plugin.launchIo {
            endPlaytimeSessions(playerUuid)
        }
    }

    override fun adminActions() = playtimeAdminActions()
}
