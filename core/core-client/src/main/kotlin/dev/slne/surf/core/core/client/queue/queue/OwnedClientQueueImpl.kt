package dev.slne.surf.core.core.client.queue.queue

import dev.slne.surf.core.core.client.queue.metrics.QueueMetrics
import dev.slne.surf.core.core.client.queue.queue.cleanup.QueueCleanup
import dev.slne.surf.core.core.client.queue.queue.transfer.QueueTransferContext
import dev.slne.surf.core.core.client.queue.queue.transfer.QueueTransferProcessor
import dev.slne.surf.core.core.common.queue.queue.AbstractTickableQueue
import dev.slne.surf.core.core.common.queue.queue.tick.QueueScheduler
import dev.slne.surf.core.core.common.queue.queue.tick.SafeQueueTick
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The queue of the server this backend is: moves its players here and cleans it up. */
class OwnedClientQueueImpl(serverName: String, scheduler: QueueScheduler) :
    AbstractTickableQueue(serverName, scheduler), ClientQueue {
    private val transferProcessor = QueueTransferProcessor(
        serverName,
        store,
        GRACE_PERIOD_MS,
        tickScope,
        QueueTransferContext.Default(serverName, lockManager),
    )
    private val cleanup = QueueCleanup(this, store, lockManager)
    private val maintenance = ClientQueueMaintenance(store, lockManager, cleanup)

    companion object {
        val GRACE_PERIOD_MS = 1.minutes.inWholeMilliseconds
    }

    override fun onEnqueued() {
        QueueMetrics.recordEnqueue(serverName)
    }

    override fun onDequeued() {
        QueueMetrics.recordDequeue(serverName)
    }

    override suspend fun tick() {
        super.tick()
        QueueMetrics.recordTick()
        SafeQueueTick.tickSafeWithTimeout(this, "cleanup", 10.seconds) { cleanup.tick(tickCount) }
        // Only starts transfers; they run on [tickScope] and end on their own (QueueTransfer).
        SafeQueueTick.tickSafeWithTimeout(this, "transfers", 15.seconds) { transferProcessor.tick() }
    }

    override suspend fun clear() = maintenance.clear()
    override suspend fun forceCleanup() = maintenance.forceCleanup()
    override suspend fun fix() = maintenance.fix()
}
