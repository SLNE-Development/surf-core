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
