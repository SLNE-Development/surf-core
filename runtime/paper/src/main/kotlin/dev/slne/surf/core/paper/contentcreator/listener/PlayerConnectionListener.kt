package dev.slne.surf.core.paper.contentcreator.listener

import dev.slne.surf.core.paper.coroutine.launchIo
import dev.slne.surf.core.core.client.contentcreator.client.ContentClientManager
import dev.slne.surf.core.core.client.contentcreator.service.ContentCreatorService
import dev.slne.surf.core.paper.plugin
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent

object PlayerConnectionListener : Listener {
    @EventHandler
    fun onConnect(event: PlayerJoinEvent) {
        val playerUuid = event.player.uniqueId

        ContentCreatorService.beginSession(playerUuid)

        plugin.launchIo {
            ContentCreatorService.cacheCreator(playerUuid)
            ContentClientManager.enableStreamEventListener(playerUuid)
        }
    }

    @EventHandler
    fun onDisconnect(event: PlayerQuitEvent) {
        val creator = ContentCreatorService.endSession(event.player.uniqueId) ?: return

        plugin.launchIo {
            ContentClientManager.disableStreamEventListener(creator)
        }
    }
}
