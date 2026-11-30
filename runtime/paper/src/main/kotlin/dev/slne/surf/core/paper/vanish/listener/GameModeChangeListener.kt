package dev.slne.surf.core.paper.vanish.listener

import dev.slne.surf.core.core.common.permission.CorePermissions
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
                event.player.allowFlight = true
                event.player.isFlying = true
            }
        } else {
            if (!event.player.hasPermission(CorePermissions.Vanish.VANISH_SAVE_FLY_STATE)) {
                return
            }

            VanishService.setFlyState(event.player.uniqueId, event.player.isFlying)
        }
    }
}