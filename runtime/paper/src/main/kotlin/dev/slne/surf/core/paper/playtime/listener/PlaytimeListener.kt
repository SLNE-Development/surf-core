package dev.slne.surf.core.paper.playtime.listener

import dev.slne.surf.core.core.client.playtime.afk.AfkTracker
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerMoveEvent

/**
 * Records the activity of players for the afk detection. Playtime sessions are opened and closed
 * by [dev.slne.surf.core.paper.playtime.PaperPlaytimeFeature]'s join and quit hooks.
 */
object PlaytimeListener : Listener {
    @EventHandler
    fun onMove(event: PlayerMoveEvent) {
        if (!event.hasChangedOrientation()) return

        AfkTracker.recordActivity(event.player.uniqueId)
    }
}
