package dev.slne.surf.core.core.client.queue.queue.cleanup

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.queue.metrics.QueueMetrics
import dev.slne.surf.core.core.client.queue.queue.OwnedClientQueueImpl
import dev.slne.surf.core.core.common.queue.queue.AbstractQueue
import dev.slne.surf.core.core.common.queue.queue.QueueEntryStore
import dev.slne.surf.core.core.common.queue.queue.RedisQueueLockManager
import java.util.*
import kotlin.coroutines.cancellation.CancellationException

/**
 * Removes players whose disconnect marker (`last-seen`) is older than the grace period.
 *
 * The marker is only a hint: proxies write it on every disconnect and nothing orders those writes
 * against a later login elsewhere. A player who is online again keeps their place; only the marker
 * goes.
 */
class QueueCleanup(
    private val serverName: String,
    private val store: QueueEntryStore,
    private val dequeue: suspend (UUID) -> Boolean,
    private val withCleanupLock: suspend (suspend () -> Unit) -> Unit,
    private val isOnline: (UUID) -> Boolean = { SurfPlayer(it).isOnline },
    private val clock: () -> Long = System::currentTimeMillis,
) {
    constructor(queue: AbstractQueue, store: QueueEntryStore, lockManager: RedisQueueLockManager) : this(
        serverName = queue.serverName,
        store = store,
        dequeue = queue::dequeue,
        withCleanupLock = lockManager::withCleanupLock,
    )

    companion object {
        private val log = logger()
        private const val CLEANUP_INTERVAL_TICKS = 10L

        @JvmStatic
        private fun isExpired(now: Long, lastSeenTime: Long): Boolean {
            return now - lastSeenTime >= OwnedClientQueueImpl.GRACE_PERIOD_MS
        }
    }

    suspend fun tick(tickCount: Long) {
        if (tickCount % CLEANUP_INTERVAL_TICKS == 0L) {
            withCleanupLock {
                cleanupExpiredEntries()
            }
        }
    }

    /** @return how many entries were removed */
    suspend fun cleanupExpiredEntries(): Int {
        val now = clock()
        val allLastSeen = store.readAllLastSeen()
        var removals = 0

        try {
            for ((uuid, lastSeenTime) in allLastSeen) {
                if (isExpired(now, lastSeenTime)) {
                    removals += processExpiredEntry(uuid)
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            log.atWarning()
                .withCause(e)
                .log("Failed to cleanup expired entries for queue %s", serverName)
        }

        QueueMetrics.recordCleanupCycle(removals)
        return removals
    }

    private suspend fun processExpiredEntry(uuid: UUID): Int = try {
        if (isOnline(uuid)) {
            store.clearLastSeen(uuid)
            log.atInfo()
                .log("Cleanup: %s is online, kept in queue %s and cleared the stale disconnect marker", uuid, serverName)
            0
        } else if (dequeue(uuid)) {
            log.atInfo()
                .log("Cleanup: removed expired entry %s from queue %s", uuid, serverName)
            1
        } else {
            0
        }
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        log.atWarning()
            .withCause(e)
            .log("Cleanup: dequeue failed for %s in queue %s, attempting forced removal", uuid, serverName)
        forceRemoveEntry(uuid)
    }

    private suspend fun forceRemoveEntry(uuid: UUID): Int = try {
        store.removeAllFor(uuid)
        1
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        log.atWarning()
            .withCause(e)
            .log("Cleanup: forced removal also failed for %s in queue %s", uuid, serverName)
        0
    }
}
