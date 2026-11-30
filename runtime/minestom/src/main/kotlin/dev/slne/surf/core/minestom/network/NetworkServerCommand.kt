package dev.slne.surf.core.minestom.network

import dev.slne.surf.api.minestom.command.dsl.commandTree
import dev.slne.surf.api.minestom.command.dsl.playerExecutorSuspend
import dev.slne.surf.core.api.minestom.command.argument.permissionSurfServerArgument
import dev.slne.surf.core.api.minestom.util.toSurfPlayer
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.core.common.network.NetworkSendCommandHandler
import dev.slne.surf.core.core.common.permission.CorePermissions

fun networkServerCommand() = commandTree("nserver") {
    withPermission(CorePermissions.Network.COMMAND_NETWORK_SERVER)

    permissionSurfServerArgument("server") {
        playerExecutorSuspend { player, args ->
            val server: CommonSurfServer by args
            val surfPlayer = player.toSurfPlayer()

            NetworkSendCommandHandler.sendSelf(player, surfPlayer, server)
        }
    }
}
