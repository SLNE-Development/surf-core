package dev.slne.surf.core.core.client.queue.queue.cleanup

import dev.slne.surf.core.core.client.queue.queue.InMemoryQueueStore
import dev.slne.surf.core.core.client.queue.queue.OwnedClientQueueImpl
import java.util.*
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class QueueCleanupTest {
    private val store = InMemoryQueueStore()
    private val online = HashSet<UUID>()
    private val now = 10_000_000L
    private val cleanup = QueueCleanup(
        serverName = "target",
        store = store,
        dequeue = store::dequeue,
        withCleanupLock = { it() },
        isOnline = { it in online },
        clock = { now },
    )

    @Test
    fun `an online player with an old disconnect marker keeps their place`() = runBlocking {
        val uuid = UUID.randomUUID()
        store.enqueue(uuid)
        store.lastSeen[uuid] = now - OwnedClientQueueImpl.GRACE_PERIOD_MS - 1
        online += uuid

        assertEquals(0, cleanup.cleanupExpiredEntries())

        assertEquals(listOf(uuid), store.order)
        assertFalse(store.lastSeen.containsKey(uuid))
    }

    @Test
    fun `an offline player past the grace period is removed`() = runBlocking {
        val uuid = UUID.randomUUID()
        store.enqueue(uuid)
        store.lastSeen[uuid] = now - OwnedClientQueueImpl.GRACE_PERIOD_MS - 1

        assertEquals(1, cleanup.cleanupExpiredEntries())

        assertTrue(store.order.isEmpty())
    }

    @Test
    fun `an offline player within the grace period stays`() = runBlocking {
        val uuid = UUID.randomUUID()
        store.enqueue(uuid)
        store.lastSeen[uuid] = now - 1_000

        assertEquals(0, cleanup.cleanupExpiredEntries())

        assertEquals(listOf(uuid), store.order)
        assertTrue(store.lastSeen.containsKey(uuid))
    }
}
