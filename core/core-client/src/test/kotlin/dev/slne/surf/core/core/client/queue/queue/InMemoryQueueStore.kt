package dev.slne.surf.core.core.client.queue.queue

import dev.slne.surf.core.core.common.queue.queue.QueueEntryStore
import dev.slne.surf.core.core.common.queue.queue.entry.QueueEntry
import java.util.*

/** A [QueueEntryStore] in memory; the order of [enqueue] is the queue order. */
class InMemoryQueueStore : QueueEntryStore {
    private val entries = LinkedHashMap<UUID, QueueEntry>()
    val lastSeen = HashMap<UUID, Long>()
    val retryCounts = HashMap<UUID, Int>()
    var paused = false

    fun enqueue(uuid: UUID, addedAt: Long = 0, priority: Int = 0) {
        entries[uuid] = QueueEntry(uuid, addedAt, priority)
    }

    val order: List<UUID> get() = entries.keys.toList()

    override suspend fun topValues(count: Int): Collection<UUID> = entries.keys.take(count)
    override suspend fun getMeta(uuid: UUID): QueueEntry? = entries[uuid]

    override suspend fun getMetas(uuids: Collection<UUID>): Map<UUID, QueueEntry> =
        uuids.mapNotNull { uuid -> entries[uuid]?.let { uuid to it } }.toMap()

    override suspend fun dequeue(uuid: UUID): Boolean {
        lastSeen.remove(uuid)
        retryCounts.remove(uuid)
        return entries.remove(uuid) != null
    }

    override suspend fun removeAllFor(uuid: UUID) {
        dequeue(uuid)
    }

    override suspend fun incrementRetryCount(uuid: UUID): Int = retryCounts.merge(uuid, 1, Int::plus)!!
    override suspend fun putLastSeen(uuid: UUID, nowMs: Long) {
        lastSeen[uuid] = nowMs
    }

    override suspend fun getLastSeen(uuid: UUID): Long? = lastSeen[uuid]
    override suspend fun clearLastSeen(uuid: UUID) {
        lastSeen.remove(uuid)
    }

    override suspend fun readAllLastSeen(): Map<UUID, Long> = HashMap(lastSeen)
    override suspend fun isPaused(): Boolean = paused
}
