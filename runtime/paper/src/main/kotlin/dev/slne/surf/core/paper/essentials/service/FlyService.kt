package dev.slne.surf.core.paper.essentials.service

import org.bukkit.entity.Player

class FlyService {
    fun setFlying(player: Player, flying: Boolean, save: Boolean) {
        player.allowFlight = flying
        player.isFlying = flying

        if (save) {
            EssentialsKeys.FLY.set(player.persistentDataContainer, EssentialsKeys.FLYING, flying)
        }
    }

    fun canFly(player: Player) = player.allowFlight

    /** Whether `/fly` was switched on for [player] and is stored on the player. */
    fun isFlyingSaved(player: Player): Boolean =
        EssentialsKeys.FLY.get(player.persistentDataContainer, EssentialsKeys.FLYING) ?: false

    fun updateFlying(player: Player) {
        if (isFlyingSaved(player)) {
            setFlying(player, flying = true, save = false)
        }
    }

    companion object {
        val INSTANCE = FlyService()
    }
}

val flyService get() = FlyService.INSTANCE
