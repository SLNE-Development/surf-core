package dev.slne.surf.core.core.client.profile.menu.friends

import java.util.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SkinLookupsTest {

    private val uuid = UUID.randomUUID()
    private val calls = AtomicInteger()

    @Test
    fun `a found skin is cached`() {
        val lookups = SkinLookups<String>()

        runBlocking { lookups.preload(listOf(uuid)) { calls.incrementAndGet(); "skin" } }
        runBlocking { lookups.preload(listOf(uuid)) { calls.incrementAndGet(); "skin" } }

        assertEquals("skin", lookups.cached(uuid))
        assertEquals(1, calls.get())
    }

    @Test
    fun `a missing skin is not asked for again on every opening`() {
        val lookups = SkinLookups<String>()

        runBlocking { lookups.preload(listOf(uuid)) { calls.incrementAndGet(); null } }
        runBlocking { lookups.preload(listOf(uuid)) { calls.incrementAndGet(); null } }

        assertNull(lookups.cached(uuid))
        assertEquals(1, calls.get())
    }

    @Test
    fun `a failing lookup is remembered as missing and does not throw`() {
        val lookups = SkinLookups<String>()

        runBlocking { lookups.preload(listOf(uuid)) { calls.incrementAndGet(); error("rate limited") } }
        runBlocking { lookups.preload(listOf(uuid)) { calls.incrementAndGet(); error("rate limited") } }

        assertEquals(1, calls.get())
    }

    @Test
    fun `a blocking lookup does not hold the menu past the timeout and fills the cache later`() {
        val lookups = SkinLookups<String>(timeout = 100.milliseconds)
        val release = CountDownLatch(1)
        val done = CountDownLatch(1)

        val started = System.nanoTime()
        runBlocking {
            lookups.preload(listOf(uuid)) {
                // Blocks like a socket read without a timeout; cancelling does not interrupt it.
                release.await()
                "late skin".also { done.countDown() }
            }
        }
        val waited = (System.nanoTime() - started).let { it / 1_000_000 }

        assertTrue(waited < 2.seconds.inWholeMilliseconds, "the menu waited $waited ms")
        assertNull(lookups.cached(uuid))

        release.countDown()
        assertTrue(done.await(5, TimeUnit.SECONDS))
        Thread.sleep(50)
        assertEquals("late skin", lookups.cached(uuid))
    }

    @Test
    fun `menus opened together share one lookup`() {
        val lookups = SkinLookups<String>()
        val release = CountDownLatch(1)

        runBlocking {
            val first = launch(Dispatchers.Default) {
                lookups.preload(listOf(uuid)) { calls.incrementAndGet(); release.await(); "skin" }
            }
            val second = launch(Dispatchers.Default) {
                delay(50)
                lookups.preload(listOf(uuid)) { calls.incrementAndGet(); "other" }
            }
            delay(100)
            release.countDown()
            first.join()
            second.join()
        }

        assertEquals(1, calls.get())
        assertEquals("skin", lookups.cached(uuid))
    }
}
