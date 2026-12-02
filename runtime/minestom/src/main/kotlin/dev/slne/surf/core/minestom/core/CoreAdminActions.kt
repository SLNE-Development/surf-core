package dev.slne.surf.core.minestom.core

import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.subcommand
import dev.slne.surf.core.api.minestom.command.argument.surfBackendServerArgument
import dev.slne.surf.core.api.minestom.command.argument.surfProxyServerArgument
import dev.slne.surf.core.api.minestom.util.surfPlayer
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.client.admin.CoreAdminCommands
import dev.slne.surf.core.core.client.network.NetworkCommands
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.command.MinestomAdminAction
import dev.slne.surf.core.minestom.command.playerExecutorSuspend

/**
 * The actions of `/surfcore core`, surf-core's former `/surfcore reload|clearinternalplayercache|testawaitingsend`.
 */
fun coreAdminActions(): List<MinestomAdminAction> = listOf(
    MinestomAdminAction("reload", CorePermissions.Core.ADMIN_RELOAD, "core.admin.help.reload") {
        anyExecutor { sender, _ ->
            CoreMinestomFeature.surfServerConfiguration.reload()
            CoreAdminCommands.configReloaded(sender)
        }
    },

    MinestomAdminAction("clearplayercache", CorePermissions.Core.ADMIN_CLEAR_PLAYER_CACHE, "core.admin.help.clearplayercache") {
        anyExecutor { sender, _ -> CoreAdminCommands.clearPlayerCache(sender) }
    },

    MinestomAdminAction("testsend", CorePermissions.Core.ADMIN_TEST_SEND, "core.admin.help.testsend", "server|proxy <target>") {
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
