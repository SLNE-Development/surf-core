package dev.slne.surf.core.core.client.queue.command

import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.pagination.Pagination
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.translatedPagination
import dev.slne.surf.core.core.client.queue.metrics.QueueMetricsSnapshot
import dev.slne.surf.core.core.client.queue.queue.QueueFixResult
import dev.slne.surf.core.core.common.queue.queue.RedisQueueScore
import dev.slne.surf.core.core.common.queue.queue.entry.QueueEntry
import it.unimi.dsi.fastutil.objects.ObjectArrayList
import it.unimi.dsi.fastutil.objects.ObjectList
import java.time.Duration
import java.time.Instant
import java.util.*
import kotlin.time.Duration.Companion.seconds
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.JoinConfiguration

/**
 * Renders every message the queue commands send, so that all platforms share the exact same
 * wording and layout. Every message is rendered in the given `language` (texts `queue.*`,
 * docs/translations.md).
 */
object QueueMessages {

    private fun translate(language: String, key: String, vararg placeholders: Pair<String, Any?>): Component =
        SurfTranslations.translate(language, key, *placeholders)

    fun queueListPagination(language: String, serverName: String): Pagination<Pair<UUID, String>> =
        translatedPagination(language) {
            title { append(translate(language, "queue.list.title", "server" to serverName)) }
            rowRenderer { (uuid, name), i ->
                listOf(buildText {
                    variableKey(i + 1)
                    spacer(" — ")
                    variableValue(name)
                    hoverEvent(buildText { spacer(uuid.toString()) })
                })
            }
        }

    fun queueEmpty(language: String, serverName: String) =
        translate(language, "queue.list.empty", "server" to serverName)

    fun cleanupDone(language: String, serverName: String, sizeBefore: Int, sizeAfter: Int) = translate(
        language,
        "queue.cleanup.done",
        "server" to serverName,
        "removed" to sizeBefore - sizeAfter,
        "before" to sizeBefore,
        "after" to sizeAfter,
    )

    fun queueCleared(language: String, serverName: String, size: Int) =
        translate(language, "queue.clear.done", "server" to serverName, "count" to size)

    fun playerDequeued(language: String, playerName: String, serverName: String) =
        translate(language, "queue.dequeue.done", "player" to playerName, "server" to serverName)

    fun playerNotQueued(language: String, playerName: String) =
        translate(language, "queue.player.not-queued", "player" to playerName)

    fun playerAlreadyQueued(language: String, playerName: String) =
        translate(language, "queue.player.already-queued", "player" to playerName)

    fun playerEnqueued(language: String, playerName: String, serverName: String, priority: Int?) =
        if (priority == null) {
            translate(language, "queue.enqueue.done", "player" to playerName, "server" to serverName)
        } else {
            translate(
                language,
                "queue.enqueue.done-priority",
                "player" to playerName,
                "server" to serverName,
                "priority" to priority,
            )
        }

    fun queueFixed(language: String, serverName: String, result: QueueFixResult): Component {
        val locks = result.lockReset
        val wasPaused = SurfTranslations.translator.raw(
            if (result.wasPaused) "queue.fix.yes" else "queue.fix.no",
            language
        )

        return translate(
            language,
            "queue.fix.done",
            "server" to serverName,
            "before" to result.sizeBefore,
            "after" to result.sizeAfter,
            "removed" to result.removedEntries,
            "was-paused" to wasPaused,
            "transfer-deleted" to locks.transferDeleted.toString(),
            "transfer-initialized" to locks.transferInitialized.toString(),
            "cleanup-deleted" to locks.cleanupDeleted.toString(),
            "cleanup-initialized" to locks.cleanupInitialized.toString(),
        )
    }

    fun playerQueueInfo(
        language: String,
        playerName: String,
        uuid: UUID,
        position: Int?,
        size: Int,
        meta: QueueEntry?,
        score: RedisQueueScore?,
        lastSeen: Long?,
        retryCount: Int?
    ): Component {
        val lines = ObjectArrayList<Component>()

        lines += translate(language, "queue.info.title", "player" to playerName)
        lines += translate(language, "queue.info.uuid", "uuid" to uuid.toString())
        lines += translate(language, "queue.info.position", "position" to (position ?: -1) + 1, "size" to size)

        if (meta != null) {
            val addedAt = Instant.ofEpochMilli(meta.addedAt)
            lines += translate(language, "queue.info.priority", "priority" to meta.priority)
            lines += translate(
                language,
                "queue.info.queued-at",
                "time" to addedAt.toString(),
                "ago" to secondsSince(addedAt)
            )
        }

        if (score != null) {
            lines += translate(
                language,
                "queue.info.score",
                "packed" to String.format("%.0f", score.packed),
                "priority" to score.priority.toString(),
                "delta" to score.deltaMs.toString(),
                "sequence" to score.sequence.toString(),
            )
        }

        lines += if (lastSeen != null) {
            val lastSeenAt = Instant.ofEpochMilli(lastSeen)
            translate(language, "queue.info.last-seen", "time" to lastSeenAt.toString(), "ago" to secondsSince(lastSeenAt))
        } else {
            translate(language, "queue.info.last-seen-none")
        }

        lines += translate(language, "queue.info.retries", "count" to (retryCount ?: 0))

        return Component.join(JoinConfiguration.newlines(), lines)
    }

    /** The whole seconds from [since] until now, written like `1m 5s`. */
    private fun secondsSince(since: Instant): String =
        Duration.between(since, Instant.now()).toSeconds().seconds.toString()

    fun startedLoggingMetrics(language: String) = translate(language, "queue.metrics.started")

    fun stoppedLoggingMetrics(language: String) = translate(language, "queue.metrics.stopped")

    /**
     * Renders the metrics overview in [language] as one component per message, in send order.
     */
    fun metricsSnapshot(
        language: String,
        snapshot: QueueMetricsSnapshot,
        queueSizes: Map<String, Int>
    ): ObjectList<Component> {
        val lines = ObjectArrayList<Component>()

        lines += translate(language, "queue.metrics.title")
        lines += translate(
            language,
            "queue.metrics.transfers",
            "succeeded" to snapshot.totalTransfers,
            "failed" to snapshot.totalFailedTransfers,
            "rate" to String.format("%.1f%%", snapshot.transferSuccessRate * 100),
        )
        lines += translate(
            language,
            "queue.metrics.enqueues",
            "enqueues" to snapshot.totalEnqueues,
            "dequeues" to snapshot.totalDequeues,
        )
        lines += translate(
            language,
            "queue.metrics.expiries",
            "grace" to snapshot.totalGraceExpiries,
            "retries" to snapshot.totalRetryExhausted,
        )
        lines += translate(
            language,
            "queue.metrics.lock",
            "acquired" to snapshot.totalLockAcquired,
            "attempts" to snapshot.totalLockAttempts,
            "rate" to String.format("%.1f%%", snapshot.lockAcquisitionRate * 100),
        )
        lines += translate(
            language,
            "queue.metrics.cleanup",
            "cycles" to snapshot.totalCleanupCycles,
            "removals" to snapshot.totalCleanupRemovals,
        )
        lines += translate(language, "queue.metrics.ticks", "ticks" to snapshot.totalTicks)

        if (queueSizes.isNotEmpty()) {
            lines += translate(language, "queue.metrics.per-queue-title")
            for ((name, size) in queueSizes) {
                val perQueue = snapshot.perQueue[name]
                lines += translate(
                    language,
                    "queue.metrics.per-queue",
                    "server" to name,
                    "size" to size,
                    "transfers" to (perQueue?.transfers ?: 0),
                    "failed" to (perQueue?.failedTransfers ?: 0),
                    "skips" to (perQueue?.skips ?: 0),
                )
            }
        }

        return lines
    }

    fun queuePaused(language: String, serverName: String) =
        translate(language, "queue.pause.done", "server" to serverName)

    fun queueResumed(language: String, serverName: String) =
        translate(language, "queue.resume.done", "server" to serverName)

    fun queuePauseStatus(language: String, serverName: String, paused: Boolean) =
        translate(language, if (paused) "queue.status.paused" else "queue.status.running", "server" to serverName)
}
