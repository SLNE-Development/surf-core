package dev.slne.surf.core.paper.hub

import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.playerExecutor
import dev.slne.surf.core.core.common.hub.WhereAmICommandHandler
import dev.slne.surf.core.core.common.permission.CorePermissions

fun whereAmICommand() = commandTree("whereami") {
    withPermission(CorePermissions.Hub.COMMAND_WHERE_AM_I)
    playerExecutor { player, _ ->
        WhereAmICommandHandler.send(player, player.uniqueId, player.name)
    }
}
