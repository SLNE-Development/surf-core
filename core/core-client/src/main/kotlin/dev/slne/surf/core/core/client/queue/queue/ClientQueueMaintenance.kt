package dev.slne.surf.core.core.client.queue.queue

import dev.slne.surf.core.core.client.queue.queue.cleanup.QueueCleanup
import dev.slne.surf.core.core.common.queue.queue.RedisQueueLockManager
import dev.slne.surf.core.core.common.queue.queue.RedisQueueStore

/** The admin operations of [ClientQueue], shared by the owned and the remote queue of a backend. */
internal class ClientQueueMaintenance(
    private val store: RedisQueueStore,
    private val lockManager: RedisQueueLockManager,
    private val cleanup: QueueCleanup,
) {
    suspend fun clear() {
        store.clearEntries()
    }

    suspend fun forceCleanup() {
        cleanup.cleanupExpiredEntries()
    }

    suspend fun fix(): QueueFixResult {
        val sizeBefore = store.size()
        val wasPaused = store.isPaused()
        val lockReset = lockManager.resetLocks()
        store.setPaused(false)
        cleanup.cleanupExpiredEntries()
        val sizeAfter = store.size()

        return QueueFixResult(sizeBefore, sizeAfter, wasPaused, lockReset)
    }
}
