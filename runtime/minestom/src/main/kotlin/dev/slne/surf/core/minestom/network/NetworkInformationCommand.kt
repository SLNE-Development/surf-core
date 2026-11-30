package dev.slne.surf.core.minestom.network

import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.anyExecutorSuspend
import dev.slne.surf.api.minestom.command.dsl.commandTree
import dev.slne.surf.api.minestom.command.dsl.literalArgument
import dev.slne.surf.core.api.minestom.command.argument.playerArgument
import dev.slne.surf.core.api.minestom.command.argument.surfServerArgument
import dev.slne.surf.core.api.minestom.util.asPlayerViewer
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
            anyExecutorSuspend { executor, args ->
                val target: SurfPlayer by args
                NetworkInformationCommandHandler.sendPlayerInformation(executor, executor.asPlayerViewer(), target)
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
