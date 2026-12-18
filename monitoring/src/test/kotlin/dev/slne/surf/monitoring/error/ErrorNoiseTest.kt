package dev.slne.surf.monitoring.error

import java.io.IOException
import java.net.BindException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.nio.channels.ClosedChannelException
import java.util.concurrent.CancellationException
import java.util.concurrent.RejectedExecutionException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The cases are the events found in the production GlitchTip project. */
class ErrorNoiseTest {
    private val owners = mapOf(
        "dev.slne.surf.rabbitmq." to "surf-rabbitmq-paper",
        "dev.slne.surf.redis." to "surf-redis-velocity",
        "com.velocityctd." to "velocityctd",
        "com.example.shop." to "shop",
    )

    private fun ownerOf(type: String) = owners.entries.firstOrNull { type.startsWith(it.key) }?.value
    private fun featureOf(type: String) = if (type.startsWith("dev.slne.surf.core.")) "friends" else null

    private fun <T : Throwable> T.at(vararg types: String): T = apply {
        stackTrace = types.map { StackTraceElement(it, "run", "X.kt", 1) }.toTypedArray()
    }

    private fun isNoise(
        throwable: Throwable,
        capture: Capture = Capture.LOG,
        details: ErrorDetails = ErrorDetails(),
    ) = ErrorNoise.isNoise(throwable, capture, details, ::ownerOf, ErrorAttribution::isFrameworkPlugin, ::featureOf)

    // Shaded library types, matched by their simple name.
    private class NativeIoException(message: String) : IOException(message)
    private class RedisTimeoutException(message: String) : RuntimeException(message)
    private class RedisException(cause: Throwable) : RuntimeException(cause.toString(), cause)

    private fun rabbitReconnect() = IOException(
        "Error when opening network connection",
        ConnectException("io_uring connect(..) failed with error(-104): Connection reset by peer")
            .at("dev.slne.surf.rabbitmq.shaded.io.netty.channel.unix.Errors"),
    ).at("dev.slne.surf.rabbitmq.libs.com.rabbitmq.client.impl.NettyFrameHandlerFactory")

    @Test
    fun `lost connections reported by the infrastructure are noise`() {
        val backendDown = ConnectException("finishConnect(..) failed with error(-111): Connection refused")
            .at("io.netty.channel.unix.Errors")
        val message = ErrorDetails(message = "[connected player] Ammo: unable to connect to server lobby01")

        assertTrue(isNoise(backendDown, details = message))
        assertTrue(isNoise(rabbitReconnect()))
        assertTrue(isNoise(NativeIoException("io_uring read(..) failed with error(-104): Connection reset by peer").at()))
        assertTrue(isNoise(SocketException("Connection reset").at()))
        assertTrue(isNoise(ClosedChannelException().at()))
        // Netty throws it without a message
        assertTrue(isNoise(IOException("Error when opening network connection", NoRouteToHostException().at()).at()))
    }

    @Test
    fun `the proxy's own redis heartbeat is infrastructure`() {
        val failure = RedisException(NativeIoException("recvAddress(..) failed with error(-104): Connection reset by peer").at())
            .at("com.velocityctd.proxy.redis.depot.proxy.ProxyDepotService")

        assertTrue(isNoise(failure, Capture.TASK, ErrorDetails(tags = mapOf("plugin.reported" to "Velocity-CTD"))))
        assertFalse(isNoise(failure, Capture.TASK, ErrorDetails(tags = mapOf("plugin.reported" to "shop"))))
    }

    @Test
    fun `a lost connection that broke something is sent`() {
        val ownCode = RuntimeException("save failed", rabbitReconnect()).at("com.example.shop.ShopService")
        val feature = RuntimeException("load failed", rabbitReconnect()).at("dev.slne.surf.core.core.friends.Friends")
        assertFalse(isNoise(ownCode))
        assertFalse(isNoise(feature))

        val startup = ErrorDetails(message = "Error occurred while enabling surf-rabbitmq-paper v1.0")
        assertFalse(isNoise(rabbitReconnect(), details = startup))

        for (capture in Capture.entries - setOf(Capture.LOG, Capture.TASK)) {
            assertFalse(isNoise(rabbitReconnect(), capture), capture.id)
        }
    }

    @Test
    fun `other io failures are sent`() {
        assertFalse(isNoise(BindException("Address already in use").at()))
        assertFalse(isNoise(IOException("No space left on device").at()))
        assertFalse(isNoise(IllegalStateException("Response queue is full").at()))
        // the connection is only a wrapper here, the cause is something else
        assertFalse(isNoise(IOException("Connection reset", IllegalStateException("bug").at()).at()))
    }

    @Test
    fun `only the keep-alive timeout of redisson is noise`() {
        val ping = RedisTimeoutException("Command execution timeout for command: (PING), params: []")
            .at("dev.slne.surf.redis.libs.redisson.client.RedisConnection")
        val pool = RedisTimeoutException("Unable to acquire connection! Increase connection pool size.")
            .at("dev.slne.surf.redis.libs.redisson.command.RedisExecutor")

        assertTrue(isNoise(ping))
        assertFalse(isNoise(pool))
    }

    @Test
    fun `coroutines that outlive their plugin are noise`() {
        val closed = RejectedExecutionException("MCCoroutine-surf-stats-paper-MainThread is closed")
        val disabled = RuntimeException(
            "Plugin surf-core-paper attempted to start a new coroutine session while being disabled. Dispatchers such as …",
        ).at("dev.slne.surf.core.paper.friends.platform.PaperFriendsPlatform")

        assertTrue(isNoise(closed))
        assertTrue(isNoise(closed, Capture.COROUTINE))
        assertTrue(isNoise(disabled))
        assertTrue(isNoise(CancellationException("StandaloneCoroutine was cancelled")))

        assertFalse(isNoise(closed, Capture.COMMAND))
        assertFalse(isNoise(RejectedExecutionException("queue is full")))
    }

    @Test
    fun `a coroutine timeout is a failure, not a cancellation`() {
        val timeout = runCatching { runBlocking { withTimeout(1) { delay(10_000) } } }.exceptionOrNull()!!

        assertTrue(timeout is CancellationException)
        assertFalse(isNoise(timeout))
    }
}
