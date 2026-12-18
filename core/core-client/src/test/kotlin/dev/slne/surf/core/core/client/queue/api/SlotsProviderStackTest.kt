package dev.slne.surf.core.core.client.queue.api

import dev.slne.surf.core.api.queue.SurfQueueAvailableSlotsProvider
import dev.slne.surf.core.api.server.SurfServer
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class SlotsProviderStackTest {
    private fun provider(slots: Int) = object : SurfQueueAvailableSlotsProvider {
        override suspend fun getAvailableSlots(server: SurfServer): Int = slots
    }

    private val default = provider(0)

    @Test
    fun `the newest provider is used and unregistering restores the previous one`() {
        val stack = SlotsProviderStack(default)
        val first = provider(1)
        val second = provider(2)

        val firstHandle = stack.push(first)
        assertSame(first, stack.current)
        val secondHandle = stack.push(second)
        assertSame(second, stack.current)

        secondHandle.unregister()
        assertSame(first, stack.current)
        firstHandle.unregister()
        assertSame(default, stack.current)
    }

    @Test
    fun `unregistering an older provider keeps the newer one and is idempotent`() {
        val stack = SlotsProviderStack(default)
        val first = provider(1)
        val second = provider(2)
        val firstHandle = stack.push(first)
        stack.push(second)

        firstHandle.unregister()
        firstHandle.unregister()
        assertSame(second, stack.current)
    }

    @Test
    fun `the same provider pushed twice needs both handles closed`() {
        val stack = SlotsProviderStack(default)
        val shared = provider(5)
        val a = stack.push(shared)
        val b = stack.push(shared)
        a.close()
        assertSame(shared, stack.current)
        b.close()
        assertSame(default, stack.current)
    }
}
