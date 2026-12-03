package dev.slne.surf.core.core.client.queue.queue

import dev.slne.surf.core.core.client.queue.metrics.QueueMetrics
import dev.slne.surf.core.core.client.queue.queue.cleanup.QueueCleanup
import dev.slne.surf.core.core.common.queue.queue.AbstractQueue

/** A queue of another server, as seen from a backend: no ticking, only admin operations. */
class ClientQueueImpl(serverName: String) : AbstractQueue(serverName), ClientQueue {
    private val maintenance = ClientQueueMaintenance(store, lockManager, QueueCleanup(this, store, lockManager))

    override fun onEnqueued() {
        QueueMetrics.recordEnqueue(serverName)
    }

    override fun onDequeued() {
        QueueMetrics.recordDequeue(serverName)
    }

    override suspend fun clear() = maintenance.clear()
    override suspend fun forceCleanup() = maintenance.forceCleanup()
    override suspend fun fix() = maintenance.fix()
}
