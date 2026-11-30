package dev.slne.surf.core.paper.network

import com.github.shynixn.mccoroutine.folia.launch
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.playerExecutor
import dev.slne.surf.core.api.paper.command.argument.permissionSurfServerArgument
import dev.slne.surf.core.api.paper.util.toSurfPlayer
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.core.common.network.NetworkSendCommandHandler
import dev.slne.surf.core.paper.core.PermissionRegistry
import dev.slne.surf.core.paper.core.plugin

fun networkServerCommand() = commandTree("nserver") {
    withPermission(PermissionRegistry.COMMAND_NETWORK_SERVER)

    permissionSurfServerArgument("server") {
        playerExecutor { player, args ->
            val server: CommonSurfServer by args
            val surfPlayer = player.toSurfPlayer()

            plugin.launch {
                NetworkSendCommandHandler.sendSelf(player, surfPlayer, server)
            }
        }
    }
}
