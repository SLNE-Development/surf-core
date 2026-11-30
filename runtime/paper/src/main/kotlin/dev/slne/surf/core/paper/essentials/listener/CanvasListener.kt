package dev.slne.surf.core.paper.essentials.listener

import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.paper.event.cancel
import dev.slne.surf.core.paper.essentials.service.WorldService
import dev.slne.surf.core.paper.essentials.service.lastLocationService
import dev.slne.surf.core.paper.essentials.util.permission.EssentialsPermissionRegistry
import io.canvasmc.canvas.event.EntityPortalAsyncEvent
import io.canvasmc.canvas.event.EntityTeleportAsyncEvent
import org.bukkit.World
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

        if (!player.hasPermission(EssentialsPermissionRegistry.WORLD_BYPASS)) {
            event.cancel()
            player.sendText {
                appendErrorPrefix()

                when (world.environment) {
                    World.Environment.NETHER -> error("Der Nether ist zurzeit deaktiviert.")
                    World.Environment.THE_END -> error("Das End ist zurzeit deaktiviert.")
                    else -> error("Du kannst dieses Portal nicht benutzen!")
                }
            }
        } else {
            player.sendText {
                appendSuccessPrefix()
                success("Du hast die Portal-Sperre umgangen.")
            }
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