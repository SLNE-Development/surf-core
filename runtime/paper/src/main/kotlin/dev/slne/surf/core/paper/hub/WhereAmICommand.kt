package dev.slne.surf.core.paper.hub

import dev.jorel.commandapi.kotlindsl.commandAPICommand
import dev.jorel.commandapi.kotlindsl.playerExecutor
import dev.slne.surf.core.core.client.network.HubCommands
import dev.slne.surf.core.core.common.permission.CorePermissions

/** `/whereami`: the player's server and proxy. */
fun whereAmICommand() = commandAPICommand("whereami") {
    withPermission(CorePermissions.Hub.COMMAND_WHERE_AM_I)
    playerExecutor { player, _ -> HubCommands.whereAmI(player, player.uniqueId, player.name) }
}
