package dev.slne.surf.core.paper.settings.listener

import dev.slne.surf.core.paper.coroutine.launchIo
import dev.slne.surf.core.core.client.settings.menu.SettingsMenuDrafts
import dev.slne.surf.core.core.client.settings.service.SettingsService
import dev.slne.surf.core.paper.plugin
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent

object PlayerConnectionListener : Listener {
    @EventHandler
    fun onJoin(event: PlayerJoinEvent) {
        val player = event.player
        plugin.launchIo {
            SettingsService.cacheJoinedPlayerSettings(player.uniqueId) { player.isOnline }
        }
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        SettingsService.invalidatePlayerSettingsCache(event.player.uniqueId)
        SettingsMenuDrafts.discard(event.player.uniqueId)
    }
}
