package dev.slne.surf.core.minestom.hub

import dev.slne.surf.api.minestom.command.dsl.commandTree
import dev.slne.surf.api.minestom.command.dsl.playerExecutor
import dev.slne.surf.core.core.client.network.HubCommands
import dev.slne.surf.core.core.common.permission.CorePermissions

/** `/whereami`: the player's server and proxy. */
fun whereAmICommand() = commandTree("whereami") {
    withPermission(CorePermissions.Hub.COMMAND_WHERE_AM_I)
    playerExecutor { player, _ -> HubCommands.whereAmI(player, player.uuid, player.username) }
}
