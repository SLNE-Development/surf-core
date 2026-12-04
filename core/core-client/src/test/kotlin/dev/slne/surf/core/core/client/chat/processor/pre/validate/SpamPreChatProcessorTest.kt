package dev.slne.surf.core.core.client.chat.processor.pre.validate

import java.util.*
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.minutes
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SpamPreChatProcessorTest {

    @Test
    fun `exactly amount messages per interval are allowed`() {
        for (sent in 1..5) {
            assertFalse(exceedsRateLimit(messagesSent = sent, amount = 5), "message $sent of 5")
        }
    }

    @Test
    fun `the message after amount is blocked`() {
        assertTrue(exceedsRateLimit(messagesSent = 6, amount = 5))
    }

    @Test
    fun `a limit of one allows a single message`() {
        assertFalse(exceedsRateLimit(messagesSent = 1, amount = 1))
        assertTrue(exceedsRateLimit(messagesSent = 2, amount = 1))
    }

    @Test
    fun `a repeat ignores case`() {
        assertTrue(isRepeatOf("Hallo", "hallo"))
        assertFalse(isRepeatOf(null, "hallo"))
        assertFalse(isRepeatOf("Hallo", "Hallo!"))
    }

    private var time = 0L
    private val sender = UUID.randomUUID()
    private val guard = SpamGuard(intervalMillis = { 3_000 }, amount = { 3 }, repeatMemory = 10.minutes, now = { time })

    /** [SpamGuard.check], and [SpamGuard.record] if the message passes, as the pipeline does when nothing else blocks it. */
    private fun send(sender: UUID, message: String): SpamVerdict {
        val id = UUID.randomUUID()
        return guard.check(sender, id, message).also { if (it == SpamVerdict.ALLOWED) guard.record(sender, id) }
    }

    @Test
    fun `a checked message that was released counts for nothing`() {
        repeat(5) {
            val id = UUID.randomUUID()
            assertEquals(SpamVerdict.ALLOWED, guard.check(sender, id, "hallo"))
            guard.release(sender, id)
        }

        assertEquals(SpamVerdict.ALLOWED, send(sender, "hallo"))
        assertEquals(SpamVerdict.REPEATED, guard.check(sender, UUID.randomUUID(), "hallo"))
    }

    @Test
    fun `a message still in the pipeline is a repeat for the next one`() {
        assertEquals(SpamVerdict.ALLOWED, guard.check(sender, UUID.randomUUID(), "hallo"))
        assertEquals(SpamVerdict.REPEATED, guard.check(sender, UUID.randomUUID(), "HALLO"))
    }

    @Test
    fun `messages still in the pipeline count towards the rate limit`() {
        assertEquals(SpamVerdict.ALLOWED, guard.check(sender, UUID.randomUUID(), "a"))
        assertEquals(SpamVerdict.ALLOWED, guard.check(sender, UUID.randomUUID(), "b"))
        assertEquals(SpamVerdict.ALLOWED, guard.check(sender, UUID.randomUUID(), "c"))
        assertEquals(SpamVerdict.TOO_FAST, guard.check(sender, UUID.randomUUID(), "d"))
    }

    @Test
    fun `concurrent checks never allow more than the limit`() {
        val allowed = AtomicInteger()
        val threads = (1..16).map { i ->
            Thread { if (guard.check(sender, UUID.randomUUID(), "m$i") == SpamVerdict.ALLOWED) allowed.incrementAndGet() }
        }
        threads.forEach(Thread::start)
        threads.forEach(Thread::join)

        assertEquals(3, allowed.get())
    }

    @Test
    fun `a released message frees its place`() {
        val id = UUID.randomUUID()
        assertEquals(SpamVerdict.ALLOWED, guard.check(sender, id, "a"))
        send(sender, "b")
        send(sender, "c")
        assertEquals(SpamVerdict.TOO_FAST, guard.check(sender, UUID.randomUUID(), "d"))

        guard.release(sender, id)
        assertEquals(SpamVerdict.ALLOWED, send(sender, "d"))
    }

    @Test
    fun `a reservation that is never resolved expires`() {
        guard.check(sender, UUID.randomUUID(), "hallo")
        time += 1.minutes.inWholeMilliseconds

        assertEquals(SpamVerdict.ALLOWED, send(sender, "hallo"))
    }

    @Test
    fun `record and release of a message without reservation change nothing`() {
        guard.record(sender, UUID.randomUUID())
        guard.release(sender, UUID.randomUUID())

        assertEquals(SpamVerdict.ALLOWED, send(sender, "a"))
        assertEquals(SpamVerdict.ALLOWED, send(sender, "b"))
        assertEquals(SpamVerdict.ALLOWED, send(sender, "c"))
        assertEquals(SpamVerdict.TOO_FAST, send(sender, "d"))
    }

    @Test
    fun `different messages within the limit are allowed`() {
        assertEquals(SpamVerdict.ALLOWED, send(sender, "a"))
        assertEquals(SpamVerdict.ALLOWED, send(sender, "b"))
        assertEquals(SpamVerdict.ALLOWED, send(sender, "c"))
        assertEquals(SpamVerdict.TOO_FAST, send(sender, "d"))
    }

    @Test
    fun `spamming the same message only ever reports the repeat`() {
        assertEquals(SpamVerdict.ALLOWED, send(sender, "hallo"))

        repeat(10) {
            time += 10
            assertEquals(SpamVerdict.REPEATED, send(sender, "HALLO"), "attempt $it")
        }
    }

    @Test
    fun `blocked repeats do not count towards the rate limit`() {
        assertEquals(SpamVerdict.ALLOWED, send(sender, "a"))
        repeat(5) { send(sender, "a") }

        assertEquals(SpamVerdict.ALLOWED, send(sender, "b"))
        assertEquals(SpamVerdict.ALLOWED, send(sender, "c"))
        assertEquals(SpamVerdict.TOO_FAST, send(sender, "d"))
    }

    @Test
    fun `a message blocked for the rate limit is no repeat afterwards`() {
        send(sender, "a")
        send(sender, "b")
        send(sender, "c")
        assertEquals(SpamVerdict.TOO_FAST, send(sender, "d"))

        time += 3_000
        assertEquals(SpamVerdict.ALLOWED, send(sender, "d"))
    }

    @Test
    fun `the rate limit resets after the interval`() {
        send(sender, "a")
        send(sender, "b")
        send(sender, "c")
        assertEquals(SpamVerdict.TOO_FAST, send(sender, "d"))

        time += 3_000
        assertEquals(SpamVerdict.ALLOWED, send(sender, "e"))
    }

    @Test
    fun `the repeat is forgotten after the repeat memory`() {
        send(sender, "hallo")
        time += 10.minutes.inWholeMilliseconds

        assertEquals(SpamVerdict.ALLOWED, send(sender, "hallo"))
    }

    @Test
    fun `senders are tracked separately`() {
        val other = UUID.randomUUID()
        send(sender, "hallo")

        assertEquals(SpamVerdict.ALLOWED, send(other, "hallo"))
    }
}
