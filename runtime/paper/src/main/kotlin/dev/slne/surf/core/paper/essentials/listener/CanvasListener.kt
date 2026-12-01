package dev.slne.surf.core.paper.essentials.listener

import dev.slne.surf.api.paper.event.cancel
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.service.WorldService
import dev.slne.surf.core.paper.essentials.service.lastLocationService
import io.canvasmc.canvas.event.EntityPortalAsyncEvent
import io.canvasmc.canvas.event.EntityTeleportAsyncEvent
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerTeleportEvent

object CanvasListener : Listener {
    @EventHandler
    fun onPortal(event: EntityPortalAsyncEvent) {
        val world = event.to

        if (!WorldService.isLocked(world)) {
            return
        }

        val player = event.entity as? Player ?: run {
            event.cancel()
            return
        }

        if (!player.hasPermission(CorePermissions.Essentials.WORLD_BYPASS)) {
            event.cancel()
            player.sendTranslated(portalLockedKey(world))
        } else {
            player.sendTranslated("essentials.listener.portal-bypassed")
        }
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