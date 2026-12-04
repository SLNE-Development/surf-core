package dev.slne.surf.core.paper.essentials.service

import dev.slne.surf.core.core.common.permission.CorePermissions
import org.bukkit.entity.Player

/**
 * `/god`. Bukkit stores the invulnerability with the player, so essentials marks the players who
 * made themselves invulnerable ([EssentialsKeys.GOD]) and takes it away on join once the
 * permission is gone. Invulnerability given by staff (`/god <player>`) or set by other plugins is
 * left alone.
 */
object GodService {
    /** [selfGranted]: the player switched it on for themselves, which binds it to the permission. */
    fun setGod(player: Player, god: Boolean, selfGranted: Boolean = false) {
        player.isInvulnerable = god
        if (god && selfGranted) {
            EssentialsKeys.GOD_STATE.set(player.persistentDataContainer, EssentialsKeys.GOD, true)
        } else {
            EssentialsKeys.GOD_STATE.remove(player.persistentDataContainer, EssentialsKeys.GOD)
        }
    }

    /** Call on join, on the player's thread. */
    fun checkPermission(player: Player) {
        val marked = EssentialsKeys.GOD_STATE.get(player.persistentDataContainer, EssentialsKeys.GOD) ?: false
        if (marked && !player.hasPermission(CorePermissions.Essentials.GOD_COMMAND)) {
            setGod(player, false)
        }
    }
}
