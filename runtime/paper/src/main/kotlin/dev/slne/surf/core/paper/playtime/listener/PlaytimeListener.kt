package dev.slne.surf.core.paper.playtime.listener

import dev.slne.surf.core.core.client.playtime.afk.AfkTracker
import io.papermc.paper.event.player.AsyncChatEvent
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerMoveEvent

/**
 * Records the activity of players for the afk detection: looking around, chatting, running
 * commands, clicking in inventories (menus) and interacting with blocks or items. Playtime
 * sessions are opened and closed by [dev.slne.surf.core.paper.playtime.PaperPlaytimeFeature]'s
 * join and quit hooks.
 *
 * Only input of the player counts (physical interactions such as pressure plates do not), but
 * cancelled events do on purpose: menus cancel every click, Paper fires clicks into the air
 * already cancelled, and a muted chat message or a blocked command is still the player's input.
 * So the handlers do not use `ignoreCancelled`.
 */
object PlaytimeListener : Listener {
    @EventHandler(priority = EventPriority.MONITOR)
    fun onMove(event: PlayerMoveEvent) {
        if (!event.hasChangedOrientation()) return

        AfkTracker.recordActivity(event.player.uniqueId)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onChat(event: AsyncChatEvent) {
        AfkTracker.recordActivity(event.player.uniqueId)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onCommand(event: PlayerCommandPreprocessEvent) {
        AfkTracker.recordActivity(event.player.uniqueId)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onInventoryClick(event: InventoryClickEvent) {
        val player = event.whoClicked as? Player ?: return
        AfkTracker.recordActivity(player.uniqueId)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onInteract(event: PlayerInteractEvent) {
        // Pressure plates and tripwires fire this without any input of the player.
        if (event.action == Action.PHYSICAL) return

        AfkTracker.recordActivity(event.player.uniqueId)
    }
}
