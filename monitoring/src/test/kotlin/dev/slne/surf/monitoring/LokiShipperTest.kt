package dev.slne.surf.monitoring

import dev.slne.surf.monitoring.loki.LogLine
import dev.slne.surf.monitoring.loki.LokiOptions
import dev.slne.surf.monitoring.loki.LokiShipper
import java.io.ByteArrayInputStream
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.GZIPInputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LokiShipperTest {
    private val identity = MonitoringIdentity("surf", "paper", "lobby01", "lobby")

    private fun line(text: String) = LogLine(System.nanoTime(), "INFO", "test", "main", text)

    /** The messages of every pushed body, in order. */
    private fun messages(bodies: List<ByteArray>): List<String> = bodies.flatMap { gzip ->
        val json = GZIPInputStream(ByteArrayInputStream(gzip)).readBytes().toString(Charsets.UTF_8)
        Json.parseToJsonElement(json).jsonObject["streams"]!!.jsonArray.flatMap { stream ->
            stream.jsonObject["values"]!!.jsonArray.map { it.jsonArray[1].jsonPrimitive.content }
        }
    }

    private fun waitUntil(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000
        while (!condition() && System.currentTimeMillis() < deadline) Thread.sleep(20)
        assertTrue(condition(), "condition not met in time")
    }

    @Test
    fun `a full buffer drops the oldest lines`() {
        val shipper = LokiShipper({ identity }, { 204 }, LokiOptions(batchSize = 1_000, bufferSize = 100))

        repeat(150) { shipper.offer(line("line $it")) }

        assertEquals(100, shipper.buffered)
    }

    @Test
    fun `lines are pushed in batches`() {
        val bodies = CopyOnWriteArrayList<ByteArray>()
        val shipper = LokiShipper({ identity }, { body -> bodies += body; 204 }, LokiOptions(batchSize = 10, flushMillis = 100))
        shipper.start()
        try {
            repeat(25) { shipper.offer(line("line $it")) }
            waitUntil { messages(bodies).size == 25 }
            assertEquals((0 until 25).map { "line $it" }, messages(bodies))
            assertTrue(bodies.size >= 3)
        } finally {
            shipper.stop()
        }
    }

    @Test
    fun `a failed push is retried and keeps the order`() {
        val bodies = CopyOnWriteArrayList<ByteArray>()
        val calls = AtomicInteger()
        val shipper = LokiShipper(
            { identity },
            { body ->
                if (calls.incrementAndGet() == 1) throw java.io.IOException("Loki down")
                bodies += body
                204
            },
            LokiOptions(batchSize = 5, flushMillis = 100),
        )
        shipper.start()
        try {
            repeat(5) { shipper.offer(line("line $it")) }
            waitUntil { messages(bodies).size == 5 }
            assertEquals((0 until 5).map { "line $it" }, messages(bodies))
        } finally {
            shipper.stop()
        }
    }

    @Test
    fun `new lines do not cut the backoff short`() {
        val calls = AtomicInteger()
        val shipper = LokiShipper(
            { identity },
            { calls.incrementAndGet(); throw java.io.IOException("Loki down") },
            LokiOptions(batchSize = 5, flushMillis = 100),
        )
        shipper.start()
        try {
            // a full batch is always waiting while lines keep coming in
            val until = System.currentTimeMillis() + 1_500
            var i = 0
            while (System.currentTimeMillis() < until) {
                shipper.offer(line("line ${i++}"))
                Thread.sleep(5)
            }
            // first push, then backoff 1 s, then 2 s: at most two pushes in 1.5 s
            assertTrue(calls.get() in 1..2, "pushes during the backoff: ${calls.get()}")
        } finally {
            shipper.stop()
        }
    }

    @Test
    fun `refused credentials keep the lines and push them again`() {
        val bodies = CopyOnWriteArrayList<ByteArray>()
        val calls = AtomicInteger()
        val shipper = LokiShipper(
            { identity },
            { body ->
                if (calls.incrementAndGet() == 1) return@LokiShipper 401
                bodies += body
                204
            },
            LokiOptions(batchSize = 3, flushMillis = 100),
        )
        shipper.start()
        try {
            repeat(3) { shipper.offer(line("line $it")) }
            waitUntil { messages(bodies).size == 3 }
            assertEquals((0 until 3).map { "line $it" }, messages(bodies))
        } finally {
            shipper.stop()
        }
    }

    @Test
    fun `shipped lines carry no ip addresses or private messages`() {
        val bodies = CopyOnWriteArrayList<ByteArray>()
        val shipper = LokiShipper({ identity }, { body -> bodies += body; 204 }, LokiOptions(batchSize = 2, flushMillis = 100))
        shipper.start()
        try {
            shipper.offer(line("Notch[/203.0.113.7:51234] logged in"))
            shipper.offer(line("Notch issued server command: /msg Alex secret"))
            waitUntil { messages(bodies).size == 2 }
            assertEquals(listOf("Notch[/<ip>:51234] logged in", "Notch issued server command: /msg <redacted>"), messages(bodies))
        } finally {
            shipper.stop()
        }
    }

    @Test
    fun `excluded loggers match by name or prefix`() {
        val options = LokiOptions(excludedLoggers = setOf("Chat", "com.example.")).sanitized()
        assertTrue(options.excludes("Chat"))
        assertTrue(options.excludes("com.example.chat.Logger"))
        assertFalse(options.excludes("Chatter"))
        assertFalse(options.excludes("Minecraft"))
    }

    @Test
    fun `a rejected batch is dropped instead of retried forever`() {
        val bodies = CopyOnWriteArrayList<ByteArray>()
        val shipper = LokiShipper(
            { identity },
            { body -> bodies += body; if (messages(listOf(body)).any { it.startsWith("bad") }) 400 else 204 },
            LokiOptions(batchSize = 2, flushMillis = 100),
        )
        shipper.start()
        try {
            repeat(2) { shipper.offer(line("bad $it")) }
            waitUntil { messages(bodies).size >= 2 }
            repeat(2) { shipper.offer(line("good $it")) }
            waitUntil { messages(bodies).containsAll(listOf("good 0", "good 1")) }
            // A retried batch would be put back in front of the new lines and sent again.
            val sent = messages(bodies)
            assertEquals(listOf("bad 0", "bad 1", "good 0", "good 1"), sent)
        } finally {
            shipper.stop()
        }
    }
}
