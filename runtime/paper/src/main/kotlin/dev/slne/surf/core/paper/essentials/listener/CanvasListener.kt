package dev.slne.surf.core.paper.essentials.listener

import dev.slne.surf.core.paper.essentials.service.lastLocationService
import io.canvasmc.canvas.event.EntityPortalAsyncEvent
import io.canvasmc.canvas.event.EntityTeleportAsyncEvent
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerTeleportEvent

object CanvasListener : Listener {
    /** The world lock for every entity, see [WorldLockListener]. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onPortal(event: EntityPortalAsyncEvent) {
        if (denyWorldEntry(event.entity, event.from, event.to, portal = true)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onTeleport(event: EntityTeleportAsyncEvent) {
        if (denyWorldEntry(event.entity, event.from.world, event.to.world, portal = false)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    fun onPlayerTeleport(event: EntityTeleportAsyncEvent) {
        val player = event.entity as? Player ?: return

        if (event.isCancelled) {
            return
        }

        if (event.cause != PlayerTeleportEvent.TeleportCause.COMMAND && event.cause != PlayerTeleportEvent.TeleportCause.PLUGIN) {
            return
        }

        lastLocationService.setLatestLocation(player.uniqueId, event.from)
    }
}