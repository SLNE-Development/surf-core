package dev.slne.surf.core.paper.tab.listener

import dev.slne.surf.core.core.client.tab.service.TablistService
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerShowEntityEvent

/**
 * Shows a player's entry to a viewer again when the viewer may see them again: Paper then resends
 * the entry with the server's display name, which replaces the name shown to that viewer. Join and
 * quit are handled by [dev.slne.surf.core.paper.tab.PaperTabFeature]'s hooks.
 */
object PlayerListener : Listener {
    @EventHandler
    fun onShow(event: PlayerShowEntityEvent) {
        val target = event.entity as? Player ?: return

        TablistService.refreshEntryFor(event.player.uniqueId, target.uniqueId)
    }
}
