package dev.slne.surf.core.paper.essentials.listener

import dev.slne.surf.api.paper.event.cancel
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.service.WorldService
import org.bukkit.World
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityPortalEvent
import org.bukkit.event.world.WorldLoadEvent

object WorldListener : Listener {
    /** Worlds loaded after the start (`world load`, other plugins); the others migrate on enable. */
    @EventHandler
    fun onWorldLoad(event: WorldLoadEvent) {
        WorldService.migrateKeys(event.world)
    }

    @EventHandler
    fun onPortal(event: EntityPortalEvent) {
        val world = event.to?.world ?: return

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
}

/** The message for a portal into the locked [world] (also used by [CanvasListener]). */
internal fun portalLockedKey(world: World): String = when (world.environment) {
    World.Environment.NETHER -> "essentials.listener.portal-nether-locked"
    World.Environment.THE_END -> "essentials.listener.portal-end-locked"
    else -> "essentials.listener.portal-locked"
}
