package dev.slne.surf.core.core.client.queue.queue.transfer

import dev.slne.surf.core.core.client.queue.queue.InMemoryQueueStore
import java.util.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import net.kyori.adventure.text.Component
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class QueueTransferProcessorTest {
    private val store = InMemoryQueueStore()
    private val context = FakeContext()
    private val a = UUID.randomUUID()
    private val b = UUID.randomUUID()
    private val c = UUID.randomUUID()

    @Test
    fun `a closed server holds the queue without strikes or messages`() = runBlocking {
        store.enqueue(a)
        context.result = TransferAction.SERVER_CLOSED to Component.text("restarting")
        val processor = processor()

        repeat(10) { tickAndSettle(processor) }

        assertEquals(listOf(a), store.order)
        assertNull(store.retryCounts[a])
        assertTrue(context.notifications.isEmpty())
        assertTrue(context.connects.size > 1, "the queue keeps trying once the backoff passed")
    }

    @Test
    fun `a full server holds the queue without strikes`() = runBlocking {
        store.enqueue(a)
        context.result = TransferAction.SERVER_FULL to null
        val processor = processor()

        repeat(10) { tickAndSettle(processor) }

        assertEquals(listOf(a), store.order)
        assertNull(store.retryCounts[a])
    }

    @Test
    fun `a player the server does not allow leaves the queue with one message`() = runBlocking {
        store.enqueue(a)
        context.result = TransferAction.NOT_ALLOWED to Component.text("not whitelisted")
        val processor = processor()

        repeat(3) { tickAndSettle(processor) }

        assertTrue(store.order.isEmpty())
        assertEquals(listOf(a to QueueTransferProcessor.REFUSED_REASON_KEY), context.notifications)
        assertEquals(1, context.connects.size)
    }

    @Test
    fun `a player removed after failed attempts is told so`() = runBlocking {
        store.enqueue(a)
        context.result = TransferAction.TIMEOUT to null
        val processor = processor()

        repeat(30) { tickAndSettle(processor) }

        assertTrue(store.order.isEmpty())
        assertEquals(QueueTransferProcessor.MAX_FAILURES, context.connects.size)
        assertEquals(listOf(a to QueueTransferProcessor.REMOVED_AFTER_RETRIES_KEY), context.notifications)
    }

    @Test
    fun `a skipped player keeps their place and goes first once ready`() = runBlocking {
        store.enqueue(a, priority = 5)
        store.enqueue(b)
        store.enqueue(c)
        context.slots = 1
        context.offline += a
        val processor = processor()

        tickAndSettle(processor)

        assertEquals(listOf(b), context.connects, "b moves while a is offline")
        assertEquals(listOf(a, c), store.order, "a keeps the head of the queue")

        context.offline -= a
        context.now += QueueTransferProcessor.SKIP_MS + 10_000
        tickAndSettle(processor)

        assertEquals(listOf(b, a), context.connects, "a goes before c once back")
        assertEquals(listOf(c), store.order)
    }

    @Test
    fun `a player ready for transfer loses a stale disconnect marker`() = runBlocking {
        store.enqueue(a)
        store.lastSeen[a] = 0
        context.result = TransferAction.SERVER_FULL to null
        val processor = processor()

        tickAndSettle(processor)

        assertFalse(store.lastSeen.containsKey(a))
    }

    @Test
    fun `an offline player leaves the queue after the grace period`() = runBlocking {
        store.enqueue(a)
        context.offline += a
        val processor = processor()

        tickAndSettle(processor)
        assertEquals(listOf(a), store.order)

        context.now += GRACE_MS + QueueTransferProcessor.SKIP_MS + 10_000
        tickAndSettle(processor)

        assertTrue(store.order.isEmpty())
        assertTrue(context.connects.isEmpty())
    }

    private fun CoroutineScope.processor() =
        QueueTransferProcessor("target", store, GRACE_MS, this, context)

    /** One tick, then everything it launched; afterwards past any backoff. */
    private suspend fun CoroutineScope.tickAndSettle(processor: QueueTransferProcessor) {
        processor.tick()
        coroutineContext[Job]!!.children.forEach { it.join() }
        context.now += 10_000
    }

    private class FakeContext : QueueTransferContext {
        var now = 1_000_000L
        var slots = 10
        var result: Pair<TransferAction, Component?> = TransferAction.DONE to null
        val offline = HashSet<UUID>()
        val connects = ArrayList<UUID>()
        val notifications = ArrayList<Pair<UUID, String>>()

        override val isLoaded = true
        override suspend fun availableSlots() = slots
        override val maxTransfersPerTick = 1
        override fun now() = now
        override suspend fun <T> withTransferLock(block: suspend (acquired: Boolean) -> T): T = block(true)

        override fun prepare(uuid: UUID): TransferPreparation =
            if (uuid in offline) TransferPreparation.Rejected(TransferAction.PLAYER_NOT_FOUND) else TransferPreparation.Ready

        override suspend fun connect(uuid: UUID): Pair<TransferAction, Component?> {
            connects += uuid
            return result
        }

        override fun notify(uuid: UUID, key: String, vararg placeholders: Pair<String, Any?>) {
            notifications += uuid to key
        }
    }

    private companion object {
        const val GRACE_MS = 60_000L
    }
}
