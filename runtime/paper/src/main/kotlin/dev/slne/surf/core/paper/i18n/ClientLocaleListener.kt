package dev.slne.surf.core.paper.i18n

import dev.slne.surf.core.core.client.i18n.PlayerLanguageTracker
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerLocaleChangeEvent

/** Tells [PlayerLanguageTracker] about the new locale when a client changes its language. */
object ClientLocaleListener : Listener {
    /** Paper fires the event before `Player.locale()` answers the new locale, so it is passed on. */
    @EventHandler(priority = EventPriority.MONITOR)
    fun onLocaleChange(event: PlayerLocaleChangeEvent) {
        PlayerLanguageTracker.onClientLocaleChanged(event.player.uniqueId, event.locale())
    }
}
