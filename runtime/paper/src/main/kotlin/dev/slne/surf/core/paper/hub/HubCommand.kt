package dev.slne.surf.core.paper.hub

import dev.jorel.commandapi.kotlindsl.commandAPICommand
import dev.slne.surf.core.api.paper.util.surfPlayer
import dev.slne.surf.core.core.client.network.HubCommands
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.playerExecutorSuspend

/** `/hub` (`/lobby`, `/l`): sends the player to the emptiest lobby server. */
fun hubCommand() = commandAPICommand("hub") {
    withAliases("lobby", "l")
    withPermission(CorePermissions.Hub.COMMAND_HUB)

    playerExecutorSuspend { player, _ -> HubCommands.sendToHub(player, player.surfPlayer) }
}
