package dev.slne.surf.core.paper.essentials.service

import dev.slne.surf.core.core.common.permission.CorePermissions
import org.bukkit.GameMode
import org.bukkit.entity.Player

class FlyService {
    /**
     * Switches the `/fly` state of [player]. In creative and spectator mode the game mode itself
     * decides about flight, so only the stored state changes there.
     */
    fun setFlying(player: Player, flying: Boolean, save: Boolean) {
        if (flying || !player.gameMode.allowsFlight()) {
            player.allowFlight = flying
            player.isFlying = flying
        }

        if (save) {
            EssentialsKeys.FLY.set(player.persistentDataContainer, EssentialsKeys.FLYING, flying)
        }
    }

    fun canFly(player: Player) = player.allowFlight

    /** Whether `/fly` is on for [player]: the stored state in creative/spectator, else the flight ability. */
    fun isFlyEnabled(player: Player): Boolean =
        if (player.gameMode.allowsFlight()) isFlyingSaved(player) else player.allowFlight

    /** Whether `/fly` was switched on for [player] and is stored on the player. */
    fun isFlyingSaved(player: Player): Boolean =
        EssentialsKeys.FLY.get(player.persistentDataContainer, EssentialsKeys.FLYING) ?: false

    /**
     * Restores the stored `/fly` state after the game reset the flight ability (join, respawn,
     * game mode or world change). A player who lost [CorePermissions.Essentials.FLY_COMMAND] loses
     * the stored state and the flight it granted instead. Call on the player's thread.
     */
    fun updateFlying(player: Player) {
        if (!isFlyingSaved(player)) return

        if (player.hasPermission(CorePermissions.Essentials.FLY_COMMAND)) {
            setFlying(player, flying = true, save = false)
        } else {
            setFlying(player, flying = false, save = true)
        }
    }

    companion object {
        val INSTANCE = FlyService()
    }
}

/** Creative and spectator mode grant flight themselves. */
fun GameMode.allowsFlight() = this == GameMode.CREATIVE || this == GameMode.SPECTATOR

val flyService get() = FlyService.INSTANCE
