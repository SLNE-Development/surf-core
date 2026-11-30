package dev.slne.surf.core.minestom.queue.command

import dev.slne.surf.api.minestom.command.CommandAPICommand
import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.integerArgument
import dev.slne.surf.api.minestom.command.dsl.subcommand
import dev.slne.surf.api.minestom.command.executor.CommandArguments
import dev.slne.surf.core.api.minestom.command.argument.surfBackendServerArgument
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.client.command.CommandOutcome
import dev.slne.surf.core.core.client.queue.command.QueueCommands
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.core.common.queue.queue.RedisQueueScore
import dev.slne.surf.core.minestom.command.MinestomAdminAction
import dev.slne.surf.core.minestom.command.anyExecutorSuspend
import dev.slne.surf.core.minestom.command.failCommand
import dev.slne.surf.core.minestom.command.page
import dev.slne.surf.core.minestom.command.pageArgument
import dev.slne.surf.core.minestom.command.reply
import dev.slne.surf.core.minestom.command.visibleOfflinePlayerArgument
import kotlinx.coroutines.Deferred

private const val SERVER = "server"
private const val PLAYER = "spieler"
private const val PRIORITY = "prioritaet"

/** The queue the action is about: the given backend server, this server by default. */
private val CommandArguments.serverName: String
    get() = getOptional<SurfServer>(SERVER)?.name ?: SurfServer.current().name

private suspend fun CommandArguments.player(): SurfPlayer =
    get<Deferred<SurfPlayer?>>(PLAYER).await() ?: failCommand(CommandMessages.PLAYER_NOT_FOUND)

private val SurfPlayer.displayedName get() = lastKnownName ?: uuid.toString()

private fun CommandAPICommand.serverArgument() = surfBackendServerArgument(SERVER, optional = true)

/** An action that only takes the optional `[server]` argument. */
private fun serverAction(
    name: String,
    permission: String,
    description: String,
    run: suspend (serverName: String) -> CommandOutcome,
) = MinestomAdminAction(name, permission, description, "[server]") {
    serverArgument()
    anyExecutorSuspend { sender, args -> sender.reply(run(args.serverName)) }
}

/**
 * The actions of `/surfcore queue`.
 */
fun queueAdminActions() = listOf(
    MinestomAdminAction("reload", CorePermissions.Queue.ADMIN_RELOAD, "Lädt die Warteschlangen-Konfiguration neu") {
        anyExecutorSuspend { sender, _ -> sender.reply(QueueCommands.reload()) }
    },

    MinestomAdminAction("list", CorePermissions.Queue.ADMIN_LIST, "Zeigt die Spieler einer Warteschlange", "[server] [seite]") {
        serverArgument()
        pageArgument()
        anyExecutorSuspend { sender, args -> sender.reply(QueueCommands.list(args.serverName, args.page)) }
    },

    MinestomAdminAction("info", CorePermissions.Queue.ADMIN_INFO, "Zeigt den Eintrag eines Spielers", "<spieler> [server]") {
        visibleOfflinePlayerArgument(PLAYER)
        serverArgument()
        anyExecutorSuspend { sender, args ->
            val player = args.player()
            sender.reply(QueueCommands.info(player.uuid, player.displayedName, args.serverName))
        }
    },

    MinestomAdminAction(
        "enqueue",
        CorePermissions.Queue.ADMIN_ENQUEUE,
        "Reiht einen Spieler in eine Warteschlange ein",
        "<spieler> [server] [prioritaet]"
    ) {
        visibleOfflinePlayerArgument(PLAYER)
        serverArgument()
        integerArgument(PRIORITY, min = 0, max = RedisQueueScore.MAX_PRIORITY, optional = true)
        anyExecutorSuspend { sender, args ->
            val player = args.player()
            val priority = args.getOptional<Int>(PRIORITY)
            sender.reply(QueueCommands.enqueue(player.uuid, player.displayedName, args.serverName, priority))
        }
    },

    MinestomAdminAction(
        "dequeue",
        CorePermissions.Queue.ADMIN_DEQUEUE,
        "Entfernt einen Spieler aus einer Warteschlange",
        "<spieler> [server]"
    ) {
        visibleOfflinePlayerArgument(PLAYER)
        serverArgument()
        anyExecutorSuspend { sender, args ->
            val player = args.player()
            sender.reply(QueueCommands.dequeue(player.uuid, player.displayedName, args.serverName))
        }
    },

    serverAction("clear", CorePermissions.Queue.ADMIN_CLEAR, "Leert eine Warteschlange", QueueCommands::clear),
    serverAction("cleanup", CorePermissions.Queue.ADMIN_CLEANUP, "Entfernt abgelaufene Einträge", QueueCommands::cleanup),
    serverAction("fix", CorePermissions.Queue.ADMIN_FIX, "Repariert eine hängende Warteschlange", QueueCommands::fix),
    serverAction("pause", CorePermissions.Queue.ADMIN_PAUSE, "Pausiert eine Warteschlange", QueueCommands::pause),
    serverAction("resume", CorePermissions.Queue.ADMIN_RESUME, "Setzt eine Warteschlange fort", QueueCommands::resume),
    serverAction("status", CorePermissions.Queue.ADMIN_STATUS, "Zeigt, ob eine Warteschlange pausiert ist", QueueCommands::status),

    MinestomAdminAction(
        "metrics",
        CorePermissions.Queue.ADMIN_METRICS,
        "Metriken: start, stop (Protokollierung), snapshot",
        "<start|stop|snapshot>"
    ) {
        withSubcommand(subcommand("start") { anyExecutor { sender, _ -> sender.reply(QueueCommands.startMetrics()) } })
        withSubcommand(subcommand("stop") { anyExecutor { sender, _ -> sender.reply(QueueCommands.stopMetrics()) } })
        withSubcommand(subcommand("snapshot") {
            anyExecutorSuspend { sender, _ -> QueueCommands.metricsSnapshot(sender) }
        })
    },
)
