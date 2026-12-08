package dev.slne.surf.core.api.minestom.util

import dev.slne.surf.api.core.luckperms.LuckPermsAccess
import dev.slne.surf.api.minestom.permission.hasPermission
import dev.slne.surf.core.api.player.PlayerViewer
import java.util.*
import net.minestom.server.command.CommandSender
import net.minestom.server.entity.Player

/**
 * This sender as a [PlayerViewer]: a player with their permission check and the permission nodes
 * LuckPerms grants them, [PlayerViewer.CONSOLE] for every other sender.
 */
public fun CommandSender.asPlayerViewer(): PlayerViewer =
    if (this is Player) {
        PlayerViewer(uuid, { hasPermission(it) }, { luckPermsGrantedPermissions(uuid) })
    } else {
        PlayerViewer.CONSOLE
    }

/**
 * The permission nodes the player identified by [uuid] holds with value `true`, read from the
 * LuckPerms user cached on this server; empty if LuckPerms has no such user or is not installed.
 */
private fun luckPermsGrantedPermissions(uuid: UUID): Sequence<String> {
    val permissionMap = try {
        LuckPermsAccess.getUser(uuid)?.cachedData?.permissionData?.permissionMap
    } catch (_: IllegalStateException) {
        null // LuckPerms is not loaded
    } ?: return emptySequence()

    return permissionMap.entries.asSequence().filter { it.value }.map { it.key }
}
