package dev.slne.surf.core.minestom.profile.command

import dev.slne.surf.api.minestom.command.dsl.commandTree
import dev.slne.surf.api.minestom.command.dsl.playerExecutor
import dev.slne.surf.api.minestom.inventory.framework.open
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.profile.menu.own.ownProfileMenu

fun profileCommand() = commandTree("profile") {
    withPermission(CorePermissions.Profile.COMMAND_PROFILE)
    playerExecutor { player, _ ->
        ownProfileMenu.open(player)
    }
}
