package dev.slne.surf.core.paper.tab.listener

import dev.slne.surf.core.core.client.tab.service.TablistService
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerShowEntityEvent

/**
 * Re-renders a player's entry when they become visible again. Join and quit are handled by
 * [dev.slne.surf.core.paper.tab.PaperTabFeature]'s hooks.
 */
object PlayerListener : Listener {
    @EventHandler
    fun onShow(event: PlayerShowEntityEvent) {
        val target = event.entity as? Player ?: return

        TablistService.updateEntry(target.uniqueId)
    }
}
