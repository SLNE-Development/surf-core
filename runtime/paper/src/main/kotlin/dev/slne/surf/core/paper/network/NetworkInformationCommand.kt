package dev.slne.surf.core.paper.network

import com.github.shynixn.mccoroutine.folia.launch
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.literalArgument
import dev.slne.surf.core.api.paper.command.argument.playerArgument
import dev.slne.surf.core.api.paper.command.argument.surfServerArgument
import dev.slne.surf.core.api.paper.util.asPlayerViewer
import dev.slne.surf.core.paper.plugin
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
        playerArgument("target") {
            anyExecutor { executor, args ->
                val target: SurfPlayer by args
                val viewer = executor.asPlayerViewer()

                plugin.launch {
                    NetworkInformationCommandHandler.sendPlayerInformation(executor, viewer, target)
                }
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
