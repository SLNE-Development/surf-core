package dev.slne.surf.core.paper.network

import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.integerArgument
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.api.paper.command.args.MiniMessageArgument
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.paper.command.argument.offlinePlayerArgument
import dev.slne.surf.core.api.paper.command.argument.permissionSurfServerArgument
import dev.slne.surf.core.api.paper.command.argument.playerArgument
import dev.slne.surf.core.api.paper.command.argument.surfBackendServerArgument
import dev.slne.surf.core.api.paper.command.argument.surfServerArgument
import dev.slne.surf.core.api.paper.util.asPlayerViewer
import dev.slne.surf.core.api.paper.util.surfPlayer
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.client.network.NetworkCommands
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.anyExecutorSuspend
import dev.slne.surf.core.paper.command.playerExecutorSuspend
import dev.slne.surf.core.paper.transfer.TeleportManager
import dev.jorel.commandapi.kotlindsl.anyExecutor
import kotlinx.coroutines.Deferred
import net.kyori.adventure.text.Component

/**
 * The actions of `/surfcore network`: the former `/nlist`, `/ninfo`, `/nsend`, `/nserver`,
 * `/nmaxplayers`, `/lastseen`, `/nbroadcast` and `/ntp`. They keep their permission nodes.
 */
fun networkAdminActions(): List<PaperAdminAction> = listOf(
    PaperAdminAction("list", CorePermissions.Network.COMMAND_NETWORK_LIST, "network.admin.help.list") {
        anyExecutor { sender, _ -> NetworkCommands.list(sender, sender.asPlayerViewer()) }
    },

    PaperAdminAction(
        "info",
        CorePermissions.Network.COMMAND_INFO,
        "network.admin.help.info",
        "[player <player>|server <server>]",
    ) {
        anyExecutor { sender, _ -> NetworkCommands.networkInfo(sender) }

        subcommand("player") {
            withPermission(CorePermissions.Network.COMMAND_INFO_PLAYER)
            playerArgument("player")
            anyExecutorSuspend { sender, args ->
                val player: SurfPlayer by args
                NetworkCommands.playerInfo(sender, sender.asPlayerViewer(), player)
            }
        }

        subcommand("server") {
            withPermission(CorePermissions.Network.COMMAND_INFO_SERVER)
            surfServerArgument("server")
            anyExecutor { sender, args ->
                val server: CommonSurfServer by args
                NetworkCommands.serverInfo(sender, server)
            }
        }
    },

    PaperAdminAction(
        "send",
        CorePermissions.Network.COMMAND_NETWORK_SEND,
        "network.admin.help.send",
        "player <player> <server> | server <server> <target> | all <target> | current <target>",
    ) {
        subcommand("player") {
            playerArgument("player")
            surfServerArgument("server")
            anyExecutorSuspend { sender, args ->
                val player: SurfPlayer by args
                val server: CommonSurfServer by args
                NetworkCommands.sendPlayer(sender, player, server)
            }
        }

        subcommand("server") {
            surfServerArgument("server")
            surfServerArgument("target")
            anyExecutorSuspend { sender, args ->
                val server: CommonSurfServer by args
                val target: CommonSurfServer by args
                NetworkCommands.sendPlayers(sender, server.getPlayers(), target, server.name)
            }
        }

        subcommand("all") {
            surfServerArgument("target")
            anyExecutorSuspend { sender, args ->
                val target: CommonSurfServer by args
                NetworkCommands.sendPlayers(sender, SurfCoreApi.onlinePlayers(), target, null)
            }
        }

        subcommand("current") {
            surfServerArgument("target")
            anyExecutorSuspend { sender, args ->
                val target: CommonSurfServer by args
                val current = SurfServer.current()
                NetworkCommands.sendPlayers(sender, current.getPlayers(), target, current.name)
            }
        }
    },

    PaperAdminAction("server", CorePermissions.Network.COMMAND_NETWORK_SERVER, "network.admin.help.server", "<server>") {
        permissionSurfServerArgument("server")
        playerExecutorSuspend { player, args ->
            val server: CommonSurfServer by args
            NetworkCommands.sendSelf(player, player.surfPlayer, server)
        }
    },

    PaperAdminAction(
        "maxplayers",
        CorePermissions.Network.COMMAND_NETWORK_SERVER_MAX_PLAYERS,
        "network.admin.help.maxplayers",
        "<server> <max>",
    ) {
        surfBackendServerArgument("server")
        integerArgument("max", min = 1)
        anyExecutor { sender, args ->
            val server: CommonSurfServer by args
            val max: Int by args
            NetworkCommands.changeMaxPlayers(sender, server, max)
        }
    },

    PaperAdminAction("lastseen", CorePermissions.Network.COMMAND_LAST_SEEN, "network.admin.help.lastseen", "<player>") {
        offlinePlayerArgument("player")
        anyExecutorSuspend { sender, args ->
            val player: Deferred<SurfPlayer?> by args
            NetworkCommands.lastSeen(sender, sender.asPlayerViewer(), player.await())
        }
    },

    PaperAdminAction(
        "broadcast",
        CorePermissions.Network.COMMAND_NETWORK_BROADCAST,
        "network.admin.help.broadcast",
        "<message>",
    ) {
        withArguments(MiniMessageArgument("message", greedy = true))
        anyExecutor { sender, args ->
            val message: Component by args
            NetworkCommands.broadcast(sender, message)
        }
    },

    PaperAdminAction("teleport", CorePermissions.Network.COMMAND_NETWORK_TELEPORT, "network.admin.help.teleport", "<player>") {
        playerArgument("player")
        playerExecutorSuspend { player, args ->
            val target = args["player"] as SurfPlayer
            TeleportManager.teleport(player, target)
        }
    },
)
