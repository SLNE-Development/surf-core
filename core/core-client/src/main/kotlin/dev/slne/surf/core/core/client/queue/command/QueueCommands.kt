package dev.slne.surf.core.core.client.queue.command

import dev.slne.surf.api.core.util.mapAsync
import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.client.command.CommandOutcome
import dev.slne.surf.core.core.client.command.failure
import dev.slne.surf.core.core.client.command.reply
import dev.slne.surf.core.core.client.i18n.unknownPageMessage
import dev.slne.surf.core.core.client.queue.config.SurfQueueConfig
import dev.slne.surf.core.core.client.queue.metrics.QueueMetrics
import dev.slne.surf.core.core.client.queue.queue.ClientQueue
import dev.slne.surf.core.core.client.util.usernameOrUuid
import dev.slne.surf.core.core.common.queue.queue.RedisQueueService
import java.util.*
import kotlin.system.measureTimeMillis
import net.kyori.adventure.audience.Audience

/**
 * The queue admin actions of Paper and Minestom (`/surfcore queue ...`); the platforms only parse
 * the arguments. [serverName] is the queue of the backend server the action is about, `language`
 * the language of the sender every reply is rendered in.
 */
object QueueCommands {

    private fun queue(serverName: String) = RedisQueueService.getQueueByName(serverName)

    /** The admin side of the queue; every queue of a backend is a [ClientQueue]. */
    private fun clientQueue(serverName: String): ClientQueue {
        val queue = queue(serverName)
        return checkNotNull(queue as? ClientQueue) {
            "Queue ${queue.serverName} is a ${queue::class.simpleName}; admin operations need a backend queue"
        }
    }

    suspend fun reload(language: String): CommandOutcome {
        var reloaded: Boolean
        val millis = measureTimeMillis { reloaded = SurfQueueConfig.reload() }
        if (!reloaded) return failure(CommandMessages.configReloadFailed(SurfQueueConfig.FEATURE, language = language))
        return reply(CommandMessages.configReloaded(SurfQueueConfig.FEATURE, millis, language))
    }

    suspend fun list(language: String, serverName: String, page: Int): CommandOutcome {
        val entries = queue(serverName).getAllUuidsOrderedByPosition()
        if (entries.isEmpty()) return reply(QueueMessages.queueEmpty(language, serverName))
        unknownPageMessage(language, page, entries.size)?.let { return failure(it) }

        val named = entries.mapAsync { it to usernameOrUuid(it) }
        return reply(QueueMessages.queueListPagination(language, serverName).renderComponent(named, page))
    }

    suspend fun info(language: String, player: UUID, playerName: String, serverName: String): CommandOutcome {
        val queue = queue(serverName)
        if (!queue.isQueued(player)) return failure(QueueMessages.playerNotQueued(language, playerName))

        return reply(
            QueueMessages.playerQueueInfo(
                language = language,
                playerName = playerName,
                uuid = player,
                position = queue.getPosition(player),
                size = queue.size(),
                meta = queue.getEntryMeta(player),
                score = queue.getEntryScore(player),
                lastSeen = queue.getEntryLastSeen(player),
                retryCount = queue.getEntryRetryCount(player)
            )
        )
    }

    suspend fun enqueue(
        language: String,
        player: UUID,
        playerName: String,
        serverName: String,
        priority: Int?,
    ): CommandOutcome {
        val queue = queue(serverName)
        val enqueued = priority?.let { queue.enqueue(player, it) } ?: queue.enqueue(player)

        if (!enqueued) return failure(QueueMessages.playerAlreadyQueued(language, playerName))
        return reply(QueueMessages.playerEnqueued(language, playerName, serverName, priority))
    }

    suspend fun dequeue(language: String, player: UUID, playerName: String, serverName: String): CommandOutcome {
        if (!queue(serverName).dequeue(player)) {
            return failure(QueueMessages.playerNotQueued(language, playerName))
        }
        return reply(QueueMessages.playerDequeued(language, playerName, serverName))
    }

    suspend fun clear(language: String, serverName: String): CommandOutcome {
        val queue = clientQueue(serverName)
        val size = queue.size()
        queue.clear()

        return reply(QueueMessages.queueCleared(language, serverName, size))
    }

    suspend fun cleanup(language: String, serverName: String): CommandOutcome {
        val queue = clientQueue(serverName)
        val sizeBefore = queue.size()
        queue.forceCleanup()

        return reply(QueueMessages.cleanupDone(language, serverName, sizeBefore, queue.size()))
    }

    suspend fun fix(language: String, serverName: String): CommandOutcome {
        val queue = clientQueue(serverName)
        return reply(QueueMessages.queueFixed(language, serverName, queue.fix()))
    }

    suspend fun pause(language: String, serverName: String): CommandOutcome {
        queue(serverName).pause()
        return reply(QueueMessages.queuePaused(language, serverName))
    }

    suspend fun resume(language: String, serverName: String): CommandOutcome {
        queue(serverName).resume()
        return reply(QueueMessages.queueResumed(language, serverName))
    }

    suspend fun status(language: String, serverName: String): CommandOutcome =
        reply(QueueMessages.queuePauseStatus(language, serverName, queue(serverName).isPaused()))

    suspend fun metricsSnapshot(language: String, audience: Audience) {
        val snapshot = QueueMetrics.snapshot()
        val queueSizes = QueueMetrics.collectQueueSizes()

        QueueMessages.metricsSnapshot(language, snapshot, queueSizes).forEach(audience::sendMessage)
    }
}
