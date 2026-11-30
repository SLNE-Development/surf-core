package dev.slne.surf.core.paper.network

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.literalArgument
import dev.slne.surf.core.api.paper.command.argument.surfPlayerArgument
import dev.slne.surf.core.api.paper.command.argument.surfServerArgument
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.core.common.network.NetworkInformationCommandHandler
import dev.slne.surf.core.core.common.permission.CorePermissions

fun networkInformationCommand() = commandTree("ninfo") {
    withPermission(CorePermissions.Network.COMMAND_INFO)

    anyExecutor { sender, _ ->
        NetworkInformationCommandHandler.sendNetworkInformation(sender)
    }

    literalArgument("player") {
        withPermission(CorePermissions.Network.COMMAND_INFO_PLAYER)
        surfPlayerArgument("target") {
            anyExecutor { executor, args ->
                val target: SurfPlayer by args

                NetworkInformationCommandHandler.sendPlayerInformation(executor, target)
            }
        }
    }

    literalArgument("server") {
        withPermission(CorePermissions.Network.COMMAND_INFO_SERVER)
        surfServerArgument("commonSurfServer") {
            anyExecutor { executor, args ->
                val commonSurfServer: CommonSurfServer by args

                NetworkInformationCommandHandler.sendServerInformation(executor, commonSurfServer)
            }
        }
    }
}
