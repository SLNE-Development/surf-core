package dev.slne.surf.core.api.velocity.util

import com.velocitypowered.api.command.CommandSource
import com.velocitypowered.api.proxy.Player
import dev.slne.surf.core.api.player.PlayerViewer
import net.luckperms.api.LuckPermsProvider

/**
 * This source as a [PlayerViewer]: a player with their permissions, or [PlayerViewer.CONSOLE] for
 * the console and every other source that is no player.
 *
 * Velocity has no permission node listing of its own, so the granted nodes come from the cached
 * LuckPerms permission map (empty when LuckPerms is not loaded or the user is not cached).
 */
public fun CommandSource.asPlayerViewer(): PlayerViewer =
    if (this is Player) {
        val uuid = uniqueId
        PlayerViewer(uuid, ::hasPermission) { luckPermsGrantedPermissions(uuid) }
    } else {
        PlayerViewer.CONSOLE
    }

private fun luckPermsGrantedPermissions(uuid: java.util.UUID): Sequence<String> {
    val permissionMap = try {
        LuckPermsProvider.get().userManager.getUser(uuid)?.cachedData?.permissionData?.permissionMap
    } catch (_: IllegalStateException) {
        null // LuckPerms is not loaded
    } catch (_: NoClassDefFoundError) {
        null // LuckPerms is not installed
    } ?: return emptySequence()

    return permissionMap.entries.asSequence().filter { it.value }.map { it.key }
}
