package dev.slne.surf.monitoring.error

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import kotlin.io.path.walk
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/**
 * The real Sentry SDK against a fake Sentry endpoint (a local HTTP server that records envelopes):
 * an event arrives with its attribution, and one reported while the endpoint is down is kept in the
 * disk cache and arrives once the endpoint is back.
 */
class SentryDeliveryTest {
    private val received = LinkedBlockingQueue<String>()
    private var server: HttpServer? = null

    private fun startEndpoint(port: Int = 0): Int {
        val http = HttpServer.create(InetSocketAddress("127.0.0.1", port), 0)
        http.createContext("/") { exchange ->
            val raw = exchange.requestBody.readBytes()
            val body = if (exchange.requestHeaders.getFirst("Content-Encoding") == "gzip") {
                GZIPInputStream(raw.inputStream()).readBytes()
            } else {
                raw
            }
            received += "${exchange.requestURI.path}\n${body.decodeToString()}"
            val answer = "{}".toByteArray()
            exchange.sendResponseHeaders(200, answer.size.toLong())
            exchange.responseBody.use { it.write(answer) }
        }
        http.start()
        server = http
        return http.address.port
    }

    private fun stopEndpoint() {
        server?.stop(0)
        server = null
    }

    @AfterEach
    fun tearDown() {
        SurfErrorReporter.shutdown()
        stopEndpoint()
    }

    private fun failureFromDummy(message: String) = IllegalStateException(message).apply {
        stackTrace = arrayOf(
            StackTraceElement("com.example.dummy.DummyListener", "onJoin", "DummyListener.kt", 12),
            StackTraceElement("org.bukkit.plugin.java.JavaPluginLoader", "execute", null, 1),
        )
    }

    private fun awaitEnvelope(containing: String, seconds: Long): String? {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds)
        while (System.nanoTime() < deadline) {
            val next = received.poll(200, TimeUnit.MILLISECONDS) ?: continue
            if (containing in next) return next
        }
        return null
    }

    @Test
    fun `events arrive attributed and survive an outage`(@TempDir dataDirectory: Path) {
        val port = startEndpoint()
        val environment = mapOf(
            SurfErrorReporter.DSN_ENV to "http://publickey@127.0.0.1:$port/1",
            SurfErrorReporter.RETRY_INTERVAL_ENV to "1",
            SurfErrorReporter.ENVIRONMENT_ENV to "test",
        )
        SurfErrorReporter.install(
            SurfErrorReporter.Setup(
                platform = "paper",
                ownPlugin = "surf-core-paper",
                dataDirectory = dataDirectory,
                envPrefix = "",
                server = { "test01" },
                serverCategory = { "lobby" },
                ownerOf = { name -> if (name.startsWith("com.example.dummy.")) "dummy" else null },
            ),
            captureLog = false,
            environment = environment::get,
        )
        assertTrue(SurfErrorReporter.isSending)

        val code = SurfErrorReporter.report(
            failureFromDummy("boom-online"),
            Capture.LISTENER,
            ErrorDetails(player = ErrorPlayer(java.util.UUID(0, 1), "Ammo")),
        )
        val online = awaitEnvelope("boom-online", 15)
        assertNotNull(online, "the event did not arrive")
        online!!
        assertTrue(online.startsWith("/api/1/envelope/"), online)
        assertTrue("\"plugin\":\"dummy\"" in online, online)
        assertTrue("\"capture\":\"listener\"" in online, online)
        assertTrue("\"server\":\"test01\"" in online, online)
        assertTrue("\"server.category\":\"lobby\"" in online, online)
        assertTrue("\"code\":\"$code\"" in online, online)
        assertTrue("\"player.name\":\"Ammo\"" in online, online)
        assertTrue("\"environment\":\"test\"" in online, online)
        assertTrue(online.contains("\"event_id\":\"${code.lowercase()}"), online)

        // GlitchTip is down: the event goes to the disk cache …
        stopEndpoint()
        SurfErrorReporter.report(failureFromDummy("boom-offline"), Capture.TASK)
        val cache = dataDirectory.resolve(SurfErrorReporter.CACHE_FOLDER)
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15)
        while (System.nanoTime() < deadline && cachedEnvelopes(cache) == 0) Thread.sleep(100)
        assertTrue(cachedEnvelopes(cache) > 0, "nothing was cached while the endpoint was down")

        // … and arrives once it is back.
        startEndpoint(port)
        val later = awaitEnvelope("boom-offline", 30)
        assertNotNull(later, "the cached event did not arrive after the outage")
        assertTrue("\"plugin\":\"dummy\"" in later!!, later)

        val emptied = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (System.nanoTime() < emptied && cachedEnvelopes(cache) > 0) Thread.sleep(100)
        assertEquals(0, cachedEnvelopes(cache))
    }

    @Test
    fun `exception values lose private command arguments and addresses`(@TempDir dataDirectory: Path) {
        val port = startEndpoint()
        val environment = mapOf(SurfErrorReporter.DSN_ENV to "http://publickey@127.0.0.1:$port/1")
        SurfErrorReporter.install(
            SurfErrorReporter.Setup(
                platform = "paper",
                ownPlugin = "surf-core-paper",
                dataDirectory = dataDirectory,
                envPrefix = "",
                server = { "test01" },
                serverCategory = { "lobby" },
            ),
            captureLog = false,
            environment = environment::get,
        )

        // its own stack, so the throttle does not count it with the other test's events
        val failure = IllegalStateException("boom-private: Unhandled exception executing 'msg Alex my secret' in plugin Msg").apply {
            stackTrace = arrayOf(StackTraceElement("com.example.msg.MsgCommand", "execute", "MsgCommand.kt", 7))
            initCause(java.net.ConnectException("boom-cause /203.0.113.7:25565"))
        }
        SurfErrorReporter.report(failure, Capture.COMMAND)
        val envelope = awaitEnvelope("boom-private", 15)
        assertNotNull(envelope, "the event did not arrive")
        assertTrue("executing 'msg <redacted>' in plugin Msg" in envelope!!, envelope)
        assertTrue("boom-cause /<ip>:25565" in envelope, envelope)
        assertTrue("secret" !in envelope && "203.0.113.7" !in envelope, envelope)
    }

    @Test
    fun `a lost connection is not sent, the next real error is`(@TempDir dataDirectory: Path) {
        val port = startEndpoint()
        val environment = mapOf(SurfErrorReporter.DSN_ENV to "http://publickey@127.0.0.1:$port/1")
        SurfErrorReporter.install(
            SurfErrorReporter.Setup(
                platform = "velocity",
                ownPlugin = "surf-core-velocity",
                dataDirectory = dataDirectory,
                envPrefix = "",
            ),
            captureLog = false,
            environment = environment::get,
        )

        val refused = java.net.ConnectException("boom-noise: Connection refused").apply {
            stackTrace = arrayOf(StackTraceElement("io.netty.channel.unix.Errors", "newConnectException0", null, 1))
        }
        val code = SurfErrorReporter.report(refused, Capture.LOG)
        assertEquals(8, code.length)
        val real = IllegalStateException("boom-real").apply {
            stackTrace = arrayOf(StackTraceElement("com.example.real.RealTask", "run", "RealTask.kt", 3))
        }
        SurfErrorReporter.report(real, Capture.LOG)

        // events are sent in order, so the noise would have arrived first
        val first = received.poll(15, TimeUnit.SECONDS)
        assertNotNull(first, "the real error did not arrive")
        assertTrue("boom-real" in first!! && "boom-noise" !in first, first)
    }

    private fun cachedEnvelopes(cache: Path): Int =
        if (!Files.exists(cache)) 0 else cache.walk().count { it.toString().endsWith(".envelope") }
}
