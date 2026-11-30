package dev.slne.surf.core.paper.minimap

import dev.slne.surf.api.paper.event.register
import dev.slne.surf.core.core.client.minimap.config.CompanionConfigs
import dev.slne.surf.core.core.client.minimap.service.MapSyncService
import dev.slne.surf.core.paper.PaperPlayerFeature
import dev.slne.surf.core.paper.minimap.command.minimapAdminActions
import dev.slne.surf.core.paper.minimap.listener.CompanionListener
import dev.slne.surf.core.paper.minimap.listener.PluginChannelListener
import dev.slne.surf.core.paper.minimap.platform.PaperMinimapPlayer
import dev.slne.surf.core.paper.minimap.tracker.PaperTracker
import dev.slne.surf.core.paper.plugin
import org.bukkit.Bukkit

/**
 * The former surf-minimap-companion Paper plugin.
 */
object PaperMinimapFeature : PaperPlayerFeature {
    override val name = "minimap"

    override suspend fun onLoad() {
        CompanionConfigs.init()
    }

    override suspend fun onEnable() {
        PluginChannelListener.register()
        CompanionListener.register()
        PaperTracker.configure()
        syncOnlinePlayers()
    }

    override suspend fun onDisable() {
        PluginChannelListener.unregister()
    }

    override fun adminActions() = minimapAdminActions()

    // Players already online when the plugin loads late, such as after a plugin reload.
    private fun syncOnlinePlayers() {
        for (player in Bukkit.getOnlinePlayers()) {
            player.scheduler.run(plugin, {
                MapSyncService.sync(PaperMinimapPlayer(player))
                PaperTracker.reset(player)
            }, null)
            PaperTracker.track(player)
        }
    }
}
