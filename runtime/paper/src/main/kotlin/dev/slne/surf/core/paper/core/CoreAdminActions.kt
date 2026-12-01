package dev.slne.surf.core.paper.core

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.core.api.paper.command.argument.surfBackendServerArgument
import dev.slne.surf.core.api.paper.command.argument.surfProxyServerArgument
import dev.slne.surf.core.api.paper.util.surfPlayer
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.client.admin.CoreAdminCommands
import dev.slne.surf.core.core.client.network.NetworkCommands
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.playerExecutorSuspend

/**
 * The actions of `/surfcore core`, surf-core's former `/surfcore reload|clearinternalplayercache|testawaitingsend`.
 */
fun coreAdminActions(): List<PaperAdminAction> = listOf(
    PaperAdminAction("reload", CorePermissions.Core.ADMIN_RELOAD, "core.admin.help.reload") {
        anyExecutor { sender, _ ->
            PaperCoreBootstrap.surfServerConfiguration.reload()
            CoreAdminCommands.configReloaded(sender)
        }
    },

    PaperAdminAction("clearplayercache", CorePermissions.Core.ADMIN_CLEAR_PLAYER_CACHE, "core.admin.help.clearplayercache") {
        anyExecutor { sender, _ -> CoreAdminCommands.clearPlayerCache(sender) }
    },

    PaperAdminAction("testsend", CorePermissions.Core.ADMIN_TEST_SEND, "core.admin.help.testsend", "server|proxy <target>") {
        subcommand("server") {
            surfBackendServerArgument("target")
            playerExecutorSuspend { player, args ->
                val target: SurfServer by args
                NetworkCommands.sendSelf(player, player.surfPlayer, target)
            }
        }

        subcommand("proxy") {
            surfProxyServerArgument("target")
            playerExecutorSuspend { player, args ->
                val target: SurfProxyServer by args
                NetworkCommands.sendSelf(player, player.surfPlayer, target)
            }
        }
    },
)
