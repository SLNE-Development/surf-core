package dev.slne.surf.core.core.client.queue.queue.transfer

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.core.client.queue.metrics.QueueMetrics
import dev.slne.surf.core.core.common.monitoring.FeatureMetrics
import dev.slne.surf.core.core.common.queue.queue.QueueEntryStore
import dev.slne.surf.core.core.common.queue.queue.entry.QueueEntry
import dev.slne.surf.redis.libs.redisson.config.DecorrelatedJitterDelay
import dev.slne.surf.redis.libs.redisson.config.DelayStrategy
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet
import java.time.Duration
import java.util.*
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.min
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import net.kyori.adventure.text.Component

/**
 * Moves the players of one queue to its server; runs on the queue's owner (the server itself).
 *
 * All state lives on the queue's single tick thread: [tick] and the transfers it launches on
 * [scope] never run at the same time.
 *
 * A player who cannot be moved right now (offline within the grace period, switching proxies, a
 * failed attempt) is skipped for [SKIP_MS] in memory: their place in the queue, and with it their
 * priority band, stays as it is.
 */
class QueueTransferProcessor(
    private val serverName: String,
    private val store: QueueEntryStore,
    private val gracePeriodMs: Long,
    private val scope: CoroutineScope,
    private val context: QueueTransferContext,
) {
    private val inFlight = ObjectOpenHashSet<UUID>()
    private val skippedUntil = Object2LongOpenHashMap<UUID>()
    private var delay = createDelay()
    private var attempts: Int = 0
    private var nextTransferTime = Long.MIN_VALUE

    companion object {
        private val log = logger()

        /** How long a skipped player is passed over before they are tried again. */
        const val SKIP_MS = 5_000L

        /** Attempts the server may kick a player before they leave the queue. */
        const val MAX_KICKS = 5

        /** Failed attempts (timeout, error, cancelled by a plugin) before a player leaves the queue. */
        const val MAX_FAILURES = 3

        const val REMOVED_AFTER_RETRIES_KEY = "queue.transfer.removed-after-retries"
        const val REMOVED_AFTER_RETRIES_REASON_KEY = "queue.transfer.removed-after-retries-reason"
        const val REFUSED_KEY = "queue.transfer.refused"
        const val REFUSED_REASON_KEY = "queue.transfer.refused-reason"

        private fun createDelay(): DelayStrategy =
            DecorrelatedJitterDelay(Duration.ofSeconds(2), Duration.ofSeconds(5))
    }

    suspend fun tick() {
        if (!context.isLoaded) return

        // Exponential backoff: decrease CPU usage and Redis commands when the
        // queue is empty or the target server is full or closed.
        if (context.now() < nextTransferTime) return
        if (store.isPaused()) return

        try {
            val started = startTransfers()
            if (started <= 0) {
                backOff()
            } else {
                attempts = 0
                delay = createDelay()
                nextTransferTime = context.now()
            }

        } catch (e: Exception) {
            if (e is CancellationException) throw e
            log.atWarning()
                .withCause(e)
                .log("Failed to process transfers for queue %s", serverName)
        }
    }

    private fun backOff() {
        val delayDuration = delay.calcDelay(attempts)
        nextTransferTime = context.now() + delayDuration.toMillis()
        attempts++
    }

    private suspend fun startTransfers(): Int {
        val slots = context.availableSlots() ?: return 0
        val availableSlots = slots - inFlight.size

        if (availableSlots <= 0) return 0
        val maxTransfers = min(availableSlots, context.maxTransfersPerTick)

        return context.withTransferLock { acquired ->
            QueueMetrics.recordLockAttempt(acquired)
            if (acquired) {
                doStartTransfers(maxTransfers)
            } else {
                0
            }
        }
    }

    private suspend fun doStartTransfers(maxTransfers: Int): Int {
        var started = 0

        val now = context.now()
        skippedUntil.object2LongEntrySet().removeIf { it.longValue <= now }

        // In-flight and skipped entries keep their place at the head of the queue and are passed over.
        val candidates = store.topValues(maxTransfers * 3 + inFlight.size + skippedUntil.size)
            .filter { it !in inFlight && !skippedUntil.containsKey(it) }
        // One read for all candidates instead of one per candidate.
        val metas = store.getMetas(candidates)

        for (uuid in candidates) {
            if (started >= maxTransfers) break

            val entry = metas[uuid]
            if (entry == null) {
                store.removeAllFor(uuid)
                continue
            }

            when (val preparation = context.prepare(uuid)) {
                TransferPreparation.Ready -> {
                    // Online after all: a stale disconnect marker must not let the cleanup remove them.
                    markPlayerSeen(uuid)
                    inFlight.add(uuid)
                    scope.launch {
                        runTransfer(entry)
                    }
                    started++
                }

                is TransferPreparation.Rejected -> handleResult(entry, preparation.action, null)
            }
        }

        return started
    }

    private suspend fun runTransfer(entry: QueueEntry) {
        try {
            val (action, message) = context.connect(entry.uuid)
            handleResult(entry, action, message)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            log.atWarning()
                .withCause(e)
                .log("Failed to handle transfer result of %s for queue %s", entry.uuid, serverName)
        } finally {
            inFlight.remove(entry.uuid)
        }
    }

    private suspend fun handleResult(entry: QueueEntry, action: TransferAction, message: Component?) {
        val uuid = entry.uuid
        when (action) {
            TransferAction.DONE -> {
                store.dequeue(uuid)
                QueueMetrics.recordTransfer(serverName)
                FeatureMetrics.queueWait(serverName, Duration.ofMillis((context.now() - entry.addedAt).coerceAtLeast(0)))
                log.atInfo()
                    .log("Transferred %s to %s", uuid, serverName)
            }

            TransferAction.PLAYER_NOT_FOUND -> {
                handlePlayerNotFound(uuid)
            }

            TransferAction.PLAYER_NOT_CONNECTED_TO_A_SERVER,
            TransferAction.PLAYER_ALREADY_CONNECTING -> {
                QueueMetrics.recordSkip(serverName)
                markPlayerSeen(uuid)
                skipEntry(uuid)
            }

            TransferAction.PLAYER_ALREADY_ON_SERVER -> {
                store.dequeue(uuid)
                QueueMetrics.recordDequeue(serverName)
                log.atInfo().log("Player %s is already on server %s", uuid, serverName)
            }

            TransferAction.PLAYER_KICKED_FROM_SERVER -> {
                QueueMetrics.recordFailedTransfer(serverName)
                retryEntry(uuid, MAX_KICKS, message)
            }

            TransferAction.PLUGIN_CANCELLED_TRANSFER -> {
                QueueMetrics.recordFailedTransfer(serverName)
                retryEntry(uuid, MAX_FAILURES, message)
            }

            // Mostly a disturbance between the nodes: slow the whole queue down as well.
            TransferAction.ERROR,
            TransferAction.TIMEOUT -> {
                QueueMetrics.recordFailedTransfer(serverName)
                backOff()
                retryEntry(uuid, MAX_FAILURES, message)
            }

            TransferAction.NOT_ALLOWED -> {
                store.dequeue(uuid)
                QueueMetrics.recordFailedTransfer(serverName)
                QueueMetrics.recordDequeue(serverName)
                notifyWithReason(uuid, REFUSED_KEY, REFUSED_REASON_KEY, message)
                log.atInfo()
                    .log("Player %s removed from queue %s: the server does not allow them", uuid, serverName)
            }

            // Not the player's fault: the queue waits, nobody loses their place or gets a strike.
            TransferAction.SERVER_FULL,
            TransferAction.SERVER_CLOSED,
            TransferAction.SERVER_NOT_FOUND -> backOff()
        }
    }

    private suspend fun retryEntry(uuid: UUID, maxRetries: Int, reason: Component?) {
        val retryCount = store.incrementRetryCount(uuid)
        if (retryCount >= maxRetries) {
            store.dequeue(uuid)
            QueueMetrics.recordRetryExhausted()
            QueueMetrics.recordDequeue(serverName)
            notifyWithReason(uuid, REMOVED_AFTER_RETRIES_KEY, REMOVED_AFTER_RETRIES_REASON_KEY, reason)
            log.atWarning()
                .log("Player %s removed from queue %s after %d failed transfer attempts", uuid, serverName, retryCount)
        } else {
            skipEntry(uuid)
            log.atInfo()
                .log(
                    "Retrying transfer for player %s in queue %s (attempt %d/%d)",
                    uuid,
                    serverName,
                    retryCount,
                    maxRetries
                )
        }
    }

    private suspend fun handlePlayerNotFound(uuid: UUID) {
        val now = context.now()
        val lastSeen = store.getLastSeen(uuid)

        if (lastSeen == null) {
            store.putLastSeen(uuid, now)
            skipEntry(uuid)
            return
        }

        if (now - lastSeen < gracePeriodMs) {
            skipEntry(uuid)
            return
        }

        store.dequeue(uuid)
        QueueMetrics.recordGraceExpiry()
        QueueMetrics.recordDequeue(serverName)
        log.atInfo()
            .log("Player %s removed from queue %s (offline > %dms)", uuid, serverName, gracePeriodMs)
    }

    private suspend fun markPlayerSeen(uuid: UUID) {
        store.clearLastSeen(uuid)
    }

    /** Passes over [uuid] for [SKIP_MS]; their place in the queue stays. */
    private fun skipEntry(uuid: UUID) {
        skippedUntil.put(uuid, context.now() + SKIP_MS)
    }

    /** Tells [uuid] why they left the queue: [key], or [reasonKey] with the server's [reason]. */
    private fun notifyWithReason(uuid: UUID, key: String, reasonKey: String, reason: Component?) {
        try {
            if (reason == null) {
                context.notify(uuid, key, "server" to serverName)
            } else {
                context.notify(uuid, reasonKey, "server" to serverName, "reason" to reason)
            }
        } catch (e: Exception) {
            log.atWarning()
                .withCause(e)
                .log("Failed to tell player %s why they left queue %s", uuid, serverName)
        }
    }
}
