package dev.slne.surf.core.api.paper.util

import dev.slne.surf.core.api.player.PlayerViewer
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

/**
 * This sender as a [PlayerViewer]: a player with their permissions, or [PlayerViewer.CONSOLE] for
 * the console and every other sender that is no player.
 */
public fun CommandSender.asPlayerViewer(): PlayerViewer =
    if (this is Player) {
        PlayerViewer(uniqueId, ::hasPermission) {
            effectivePermissions.asSequence().filter { it.value }.map { it.permission }
        }
    } else {
        PlayerViewer.CONSOLE
    }
