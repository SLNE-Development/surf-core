package dev.slne.surf.core.minestom.queue.command

import dev.slne.surf.api.minestom.command.CommandAPICommand
import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.integerArgument
import dev.slne.surf.api.minestom.command.dsl.subcommand
import dev.slne.surf.api.minestom.command.executor.CommandArguments
import dev.slne.surf.core.api.minestom.command.argument.offlinePlayerArgument
import dev.slne.surf.core.api.minestom.command.argument.surfBackendServerArgument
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
import dev.slne.surf.core.minestom.command.MinestomAdminAction
import dev.slne.surf.core.minestom.command.anyExecutorSuspend
import dev.slne.surf.core.minestom.command.failCommand
import dev.slne.surf.core.minestom.command.page
import dev.slne.surf.core.minestom.command.pageArgument
import dev.slne.surf.core.minestom.command.reply
import kotlinx.coroutines.Deferred
import net.minestom.server.command.CommandSender

private const val SERVER = "server"
private const val PLAYER = "player"
private const val PRIORITY = "priority"

/** The queue the action is about: the given backend server, this server by default. */
private val CommandArguments.serverName: String
    get() = getOptional<SurfServer>(SERVER)?.name ?: SurfServer.current().name

private suspend fun CommandArguments.player(sender: CommandSender): SurfPlayer =
    get<Deferred<SurfPlayer?>>(PLAYER).await()
        ?: failCommand(sender.translate(CommandMessages.PLAYER_NOT_FOUND_KEY))

private fun CommandAPICommand.serverArgument() = surfBackendServerArgument(SERVER, optional = true)

/** An action that only takes the optional `[server]` argument. */
private fun serverAction(
    name: String,
    permission: String,
    description: String,
    run: suspend (language: String, serverName: String) -> CommandOutcome,
) = MinestomAdminAction(name, permission, description, "[server]") {
    serverArgument()
    anyExecutorSuspend { sender, args -> sender.reply(run(sender.language(), args.serverName)) }
}

/**
 * The actions of `/surfcore queue`.
 */
fun queueAdminActions() = listOf(
    MinestomAdminAction("reload", CorePermissions.Queue.ADMIN_RELOAD, "queue.admin.help.reload") {
        anyExecutorSuspend { sender, _ -> sender.reply(QueueCommands.reload(sender.language())) }
    },

    MinestomAdminAction("list", CorePermissions.Queue.ADMIN_LIST, "queue.admin.help.list", "[server] [page]") {
        serverArgument()
        pageArgument()
        anyExecutorSuspend { sender, args ->
            sender.reply(QueueCommands.list(sender.language(), args.serverName, args.page))
        }
    },

    MinestomAdminAction("info", CorePermissions.Queue.ADMIN_INFO, "queue.admin.help.info", "<player> [server]") {
        offlinePlayerArgument(PLAYER)
        serverArgument()
        anyExecutorSuspend { sender, args ->
            val player = args.player(sender)
            sender.reply(
                QueueCommands.info(sender.language(), player.uuid, player.lastKnownNameOrUuid(), args.serverName)
            )
        }
    },

    MinestomAdminAction(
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
            val priority = args.getOptional<Int>(PRIORITY)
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

    MinestomAdminAction(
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

    MinestomAdminAction(
        "metrics",
        CorePermissions.Queue.ADMIN_METRICS,
        "queue.admin.help.metrics",
        "<start|stop|snapshot>"
    ) {
        withSubcommand(subcommand("start") {
            anyExecutor { sender, _ -> sender.reply(QueueCommands.startMetrics(sender.language())) }
        })
        withSubcommand(subcommand("stop") {
            anyExecutor { sender, _ -> sender.reply(QueueCommands.stopMetrics(sender.language())) }
        })
        withSubcommand(subcommand("snapshot") {
            anyExecutorSuspend { sender, _ -> QueueCommands.metricsSnapshot(sender.language(), sender) }
        })
    },
)
