package dev.slne.surf.core.core.common.queue.queue

import dev.slne.surf.core.core.common.queue.queue.entry.QueueEntry
import java.util.*

/**
 * The entry operations the queue owner (transfers and cleanup) works with. Implemented by
 * [RedisQueueStore]; tests use an in-memory store.
 */
interface QueueEntryStore {
    /** The first [count] queued UUIDs in position order. */
    suspend fun topValues(count: Int): Collection<UUID>

    suspend fun getMeta(uuid: UUID): QueueEntry?

    /** The metas of [uuids] in one round trip; UUIDs without meta are missing from the map. */
    suspend fun getMetas(uuids: Collection<UUID>): Map<UUID, QueueEntry>

    /** Removes [uuid] with its meta, last-seen marker and retry count; `true` if it was queued. */
    suspend fun dequeue(uuid: UUID): Boolean

    /** Same as [dequeue], for entries that are known to be broken. */
    suspend fun removeAllFor(uuid: UUID)

    suspend fun incrementRetryCount(uuid: UUID): Int

    suspend fun putLastSeen(uuid: UUID, nowMs: Long)
    suspend fun getLastSeen(uuid: UUID): Long?
    suspend fun clearLastSeen(uuid: UUID)
    suspend fun readAllLastSeen(): Map<UUID, Long>

    suspend fun isPaused(): Boolean
}
