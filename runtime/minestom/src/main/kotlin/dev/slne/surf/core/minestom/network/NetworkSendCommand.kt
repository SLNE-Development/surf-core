package dev.slne.surf.core.minestom.network

import dev.slne.surf.api.minestom.command.dsl.anyExecutorSuspend
import dev.slne.surf.api.minestom.command.dsl.commandTree
import dev.slne.surf.api.minestom.command.dsl.literalArgument
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.minestom.command.argument.surfPlayerArgument
import dev.slne.surf.core.api.minestom.command.argument.surfServerArgument
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.common.network.NetworkSendCommandHandler
import dev.slne.surf.core.core.common.permission.CorePermissions

fun networkSendCommand() = commandTree("nsend") {
    withPermission(CorePermissions.Network.COMMAND_NETWORK_SEND)

    literalArgument("player") {
        surfPlayerArgument("player") {
            surfServerArgument("server") {
                anyExecutorSuspend { executor, args ->
                    val player: SurfPlayer by args
                    val server: CommonSurfServer by args
                    NetworkSendCommandHandler.sendPlayer(executor, player, server)
                }
            }
        }
    }

    literalArgument("server") {
        surfServerArgument("server") {
            surfServerArgument("targetServer") {
                anyExecutorSuspend { executor, args ->
                    val server: CommonSurfServer by args
                    val targetServer: CommonSurfServer by args
                    NetworkSendCommandHandler.sendPlayers(
                        executor,
                        server.getPlayers(),
                        targetServer,
                        server.name
                    )
                }
            }
        }
    }

    literalArgument("all") {
        surfServerArgument("targetServer") {
            anyExecutorSuspend { executor, args ->
                val targetServer: CommonSurfServer by args
                NetworkSendCommandHandler.sendPlayers(
                    executor,
                    SurfCoreApi.getOnlinePlayers(),
                    targetServer,
                    "global"
                )
            }
        }
    }

    literalArgument("current") {
        surfServerArgument("targetServer") {
            anyExecutorSuspend { executor, args ->
                val targetServer: CommonSurfServer by args
                val current = SurfServer.current()

                NetworkSendCommandHandler.sendPlayers(
                    executor,
                    current.getPlayers(),
                    targetServer,
                    current.name
                )
            }
        }
    }
}