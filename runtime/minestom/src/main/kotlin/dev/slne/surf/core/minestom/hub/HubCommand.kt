package dev.slne.surf.core.minestom.hub

import dev.slne.surf.api.minestom.command.dsl.commandTree
import dev.slne.surf.core.api.minestom.util.surfPlayer
import dev.slne.surf.core.core.client.network.HubCommands
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.command.playerExecutorSuspend

/** `/hub` (`/lobby`, `/l`): sends the player to the emptiest lobby server. */
fun hubCommand() = commandTree("hub") {
    withAliases("lobby", "l")
    withPermission(CorePermissions.Hub.COMMAND_HUB)

    playerExecutorSuspend { player, _ -> HubCommands.sendToHub(player, player.surfPlayer) }
}
