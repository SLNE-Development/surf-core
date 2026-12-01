package dev.slne.surf.core.paper.queue.command

import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.executors.CommandArguments
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.integerArgument
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.api.core.command.args.awaitingOrNull
import dev.slne.surf.core.api.paper.command.argument.offlinePlayerArgument
import dev.slne.surf.core.api.paper.command.argument.surfBackendServerArgument
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.client.command.CommandOutcome
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.client.queue.command.QueueCommands
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.core.common.player.lastKnownNameOrUuid
import dev.slne.surf.core.core.common.queue.queue.RedisQueueScore
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.anyExecutorSuspend
import dev.slne.surf.core.paper.command.failCommand
import dev.slne.surf.core.paper.command.page
import dev.slne.surf.core.paper.command.pageArgument
import dev.slne.surf.core.paper.command.reply
import org.bukkit.command.CommandSender

private const val SERVER = "server"
private const val PLAYER = "player"
private const val PRIORITY = "priority"

/** The queue the action is about: the given backend server, this server by default. */
private val CommandArguments.serverName: String
    get() = (getOptional(SERVER).orElse(null) as? SurfServer)?.name ?: SurfServer.current().name

private suspend fun CommandArguments.player(sender: CommandSender): SurfPlayer =
    awaitingOrNull<SurfPlayer?>(PLAYER) ?: failCommand(sender.translate(CommandMessages.PLAYER_NOT_FOUND_KEY))

private fun CommandAPICommand.serverArgument() = surfBackendServerArgument(SERVER, optional = true)

/** An action that only takes the optional `[server]` argument. */
private fun serverAction(
    name: String,
    permission: String,
    description: String,
    run: suspend (language: String, serverName: String) -> CommandOutcome,
) = PaperAdminAction(name, permission, description, "[server]") {
    serverArgument()
    anyExecutorSuspend { sender, args -> sender.reply(run(sender.language(), args.serverName)) }
}

/**
 * The actions of `/surfcore queue`.
 */
fun queueAdminActions() = listOf(
    PaperAdminAction("reload", CorePermissions.Queue.ADMIN_RELOAD, "queue.admin.help.reload") {
        anyExecutorSuspend { sender, _ -> sender.reply(QueueCommands.reload(sender.language())) }
    },

    PaperAdminAction("list", CorePermissions.Queue.ADMIN_LIST, "queue.admin.help.list", "[server] [page]") {
        serverArgument()
        pageArgument()
        anyExecutorSuspend { sender, args ->
            sender.reply(QueueCommands.list(sender.language(), args.serverName, args.page))
        }
    },

    PaperAdminAction("info", CorePermissions.Queue.ADMIN_INFO, "queue.admin.help.info", "<player> [server]") {
        offlinePlayerArgument(PLAYER)
        serverArgument()
        anyExecutorSuspend { sender, args ->
            val player = args.player(sender)
            sender.reply(
                QueueCommands.info(sender.language(), player.uuid, player.lastKnownNameOrUuid(), args.serverName)
            )
        }
    },

    PaperAdminAction(
        "enqueue",
        CorePermissions.Queue.ADMIN_ENQUEUE,
        "queue.admin.help.enqueue",
        "<player> [server] [priority]"
    ) {
        offlinePlayerArgument(PLAYER)
        serverArgument()
        integerArgument(PRIORITY, min = 0, max = RedisQueueScore.MAX_PRIORITY, optional = true)
        anyExecutorSuspend { sender, args ->
            val player = args.player(sender)
            val priority = args.getOptional(PRIORITY).orElse(null) as Int?
            sender.reply(
                QueueCommands.enqueue(
                    sender.language(),
                    player.uuid,
                    player.lastKnownNameOrUuid(),
                    args.serverName,
                    priority
                )
            )
        }
    },

    PaperAdminAction(
        "dequeue",
        CorePermissions.Queue.ADMIN_DEQUEUE,
        "queue.admin.help.dequeue",
        "<player> [server]"
    ) {
        offlinePlayerArgument(PLAYER)
        serverArgument()
        anyExecutorSuspend { sender, args ->
            val player = args.player(sender)
            sender.reply(
                QueueCommands.dequeue(sender.language(), player.uuid, player.lastKnownNameOrUuid(), args.serverName)
            )
        }
    },

    serverAction("clear", CorePermissions.Queue.ADMIN_CLEAR, "queue.admin.help.clear", QueueCommands::clear),
    serverAction("cleanup", CorePermissions.Queue.ADMIN_CLEANUP, "queue.admin.help.cleanup", QueueCommands::cleanup),
    serverAction("fix", CorePermissions.Queue.ADMIN_FIX, "queue.admin.help.fix", QueueCommands::fix),
    serverAction("pause", CorePermissions.Queue.ADMIN_PAUSE, "queue.admin.help.pause", QueueCommands::pause),
    serverAction("resume", CorePermissions.Queue.ADMIN_RESUME, "queue.admin.help.resume", QueueCommands::resume),
    serverAction("status", CorePermissions.Queue.ADMIN_STATUS, "queue.admin.help.status", QueueCommands::status),

    PaperAdminAction(
        "metrics",
        CorePermissions.Queue.ADMIN_METRICS,
        "queue.admin.help.metrics",
        "<start|stop|snapshot>"
    ) {
        subcommand("start") { anyExecutor { sender, _ -> sender.reply(QueueCommands.startMetrics(sender.language())) } }
        subcommand("stop") { anyExecutor { sender, _ -> sender.reply(QueueCommands.stopMetrics(sender.language())) } }
        subcommand("snapshot") {
            anyExecutorSuspend { sender, _ -> QueueCommands.metricsSnapshot(sender.language(), sender) }
        }
    },
)
