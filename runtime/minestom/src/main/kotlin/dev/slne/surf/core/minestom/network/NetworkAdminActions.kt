package dev.slne.surf.core.minestom.network

import dev.slne.surf.api.minestom.command.args.miniMessageArgument
import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.integerArgument
import dev.slne.surf.api.minestom.command.dsl.subcommand
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.minestom.command.argument.offlinePlayerArgument
import dev.slne.surf.core.api.minestom.command.argument.permissionSurfServerArgument
import dev.slne.surf.core.api.minestom.command.argument.playerArgument
import dev.slne.surf.core.api.minestom.command.argument.surfBackendServerArgument
import dev.slne.surf.core.api.minestom.command.argument.surfServerArgument
import dev.slne.surf.core.api.minestom.util.asPlayerViewer
import dev.slne.surf.core.api.minestom.util.minestomPlayer
import dev.slne.surf.core.api.minestom.util.surfPlayer
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.client.network.NetworkCommands
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.command.MinestomAdminAction
import dev.slne.surf.core.minestom.command.anyExecutorSuspend
import dev.slne.surf.core.minestom.command.playerExecutorSuspend
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.future.await
import net.kyori.adventure.text.Component

/**
 * The actions of `/surfcore network`: the former `/nlist`, `/ninfo`, `/nsend`, `/nserver`,
 * `/nmaxplayers`, `/lastseen`, `/nbroadcast` and `/ntp`. They keep their permission nodes.
 */
fun networkAdminActions(): List<MinestomAdminAction> = listOf(
    MinestomAdminAction("list", CorePermissions.Network.COMMAND_NETWORK_LIST, "network.admin.help.list") {
        anyExecutor { sender, _ -> NetworkCommands.list(sender, sender.asPlayerViewer()) }
    },

    MinestomAdminAction(
        "info",
        CorePermissions.Network.COMMAND_INFO,
        "network.admin.help.info",
        "[player <player>|server <server>]",
    ) {
        anyExecutor { sender, _ -> NetworkCommands.networkInfo(sender) }

        withSubcommand(subcommand("player") {
            withPermission(CorePermissions.Network.COMMAND_INFO_PLAYER)
            playerArgument("player")
            anyExecutorSuspend { sender, args ->
                val player: SurfPlayer by args
                NetworkCommands.playerInfo(sender, sender.asPlayerViewer(), player)
            }
        })

        withSubcommand(subcommand("server") {
            withPermission(CorePermissions.Network.COMMAND_INFO_SERVER)
            surfServerArgument("server")
            anyExecutor { sender, args ->
                val server: CommonSurfServer by args
                NetworkCommands.serverInfo(sender, server)
            }
        })
    },

    MinestomAdminAction(
        "send",
        CorePermissions.Network.COMMAND_NETWORK_SEND,
        "network.admin.help.send",
        "player <player> <server> | server <server> <target> | all <target> | current <target>",
    ) {
        withSubcommand(subcommand("player") {
            playerArgument("player")
            surfServerArgument("server")
            anyExecutorSuspend { sender, args ->
                val player: SurfPlayer by args
                val server: CommonSurfServer by args
                NetworkCommands.sendPlayer(sender, player, server)
            }
        })

        withSubcommand(subcommand("server") {
            surfServerArgument("server")
            surfServerArgument("target")
            anyExecutorSuspend { sender, args ->
                val server: CommonSurfServer by args
                val target: CommonSurfServer by args
                NetworkCommands.sendPlayers(sender, server.getPlayers(), target, server.name)
            }
        })

        withSubcommand(subcommand("all") {
            surfServerArgument("target")
            anyExecutorSuspend { sender, args ->
                val target: CommonSurfServer by args
                NetworkCommands.sendPlayers(sender, SurfCoreApi.onlinePlayers(), target, null)
            }
        })

        withSubcommand(subcommand("current") {
            surfServerArgument("target")
            anyExecutorSuspend { sender, args ->
                val target: CommonSurfServer by args
                val current = SurfServer.current()
                NetworkCommands.sendPlayers(sender, current.getPlayers(), target, current.name)
            }
        })
    },

    MinestomAdminAction("server", CorePermissions.Network.COMMAND_NETWORK_SERVER, "network.admin.help.server", "<server>") {
        permissionSurfServerArgument("server")
        playerExecutorSuspend { player, args ->
            val server: CommonSurfServer by args
            NetworkCommands.sendSelf(player, player.surfPlayer, server)
        }
    },

    MinestomAdminAction(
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

    MinestomAdminAction("lastseen", CorePermissions.Network.COMMAND_LAST_SEEN, "network.admin.help.lastseen", "<player>") {
        offlinePlayerArgument("player")
        anyExecutorSuspend { sender, args ->
            val player: Deferred<SurfPlayer?> by args
            NetworkCommands.lastSeen(sender, sender.asPlayerViewer(), player.await())
        }
    },

    MinestomAdminAction(
        "broadcast",
        CorePermissions.Network.COMMAND_NETWORK_BROADCAST,
        "network.admin.help.broadcast",
        "<message>",
    ) {
        miniMessageArgument("message", greedy = true)
        anyExecutor { sender, args ->
            val message: Component by args
            NetworkCommands.broadcast(sender, message)
        }
    },

    MinestomAdminAction("teleport", CorePermissions.Network.COMMAND_NETWORK_TELEPORT, "network.admin.help.teleport", "<player>") {
        playerArgument("player")
        playerExecutorSuspend { player, args ->
            val target = args.get<SurfPlayer>("player")
            NetworkCommands.teleport(player, player.surfPlayer, target) {
                val targetPlayer = target.minestomPlayer ?: return@teleport false
                player.teleport(targetPlayer.position).await()
                NetworkCommands.teleported(player, targetPlayer.username)
                true
            }
        }
    },
)
