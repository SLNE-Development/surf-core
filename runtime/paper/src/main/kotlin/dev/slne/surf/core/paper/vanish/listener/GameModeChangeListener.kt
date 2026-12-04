package dev.slne.surf.core.paper.vanish.listener

import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.plugin
import dev.slne.surf.core.paper.vanish.service.VanishService
import org.bukkit.GameMode
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerGameModeChangeEvent

object GameModeChangeListener : Listener {
    @EventHandler
    fun onGameModeChange(event: PlayerGameModeChangeEvent) {
        if (event.newGameMode == GameMode.SURVIVAL || event.newGameMode == GameMode.ADVENTURE) {
            if (!event.player.hasPermission(CorePermissions.Vanish.VANISH_SAVE_FLY_STATE)) {
                return
            }

            if (VanishService.getFlyState(event.player.uniqueId)) {
                // The event fires before the change; switching to survival or adventure resets the
                // flight abilities afterwards, so restore them on the next tick.
                val player = event.player
                player.scheduler.run(plugin, {
                    player.allowFlight = true
                    player.isFlying = true
                }, null)
            }
        } else {
            if (!event.player.hasPermission(CorePermissions.Vanish.VANISH_SAVE_FLY_STATE)) {
                return
            }

            VanishService.setFlyState(event.player.uniqueId, event.player.isFlying)
        }
    }
}