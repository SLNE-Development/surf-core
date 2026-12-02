package dev.slne.surf.core.paper.profile.command

import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.playerExecutor
import dev.slne.surf.api.paper.inventory.framework.open
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.profile.menu.own.ownProfileMenu

fun profileCommand() = commandTree("profile") {
    withPermission(CorePermissions.Profile.COMMAND_PROFILE)
    playerExecutor { player, _ ->
        ownProfileMenu.open(player)
    }
}
