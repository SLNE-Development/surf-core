package dev.slne.surf.core.launcher.server.ping

import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/**
 * Pings the server with a Minecraft status request.
 *
 * - Until the server is online, the first successful ping calls [onFirstReachable] (the online
 *   signal for platforms without a known console line, e.g. Minestom).
 * - Afterwards a [ReachabilityTracker] turns ping results into state changes; only those reach
 *   [onTransition] (unreachable after `failureThreshold` failures in a row, reachable again after
 *   the next success).
 *
 * The process exit is not watched here: `main` waits for it and reports a crash itself.
 */
class MinecraftServerPinger(
    private val host: String,
    private val port: Int,
    private val interval: Duration,
    private val timeoutMillis: Int,
    failureThreshold: Int,
    private val ping: (String, Int, Int) -> Boolean = ::isMinecraftReady
) {
    private val tracker = ReachabilityTracker(failureThreshold)

    suspend fun monitor(
        isAlive: () -> Boolean,
        isOnline: () -> Boolean,
        onFirstReachable: suspend () -> Unit,
        onTransition: suspend (ReachabilityTracker.Transition) -> Unit
    ) {
        while (coroutineContext.isActive && isAlive()) {
            delay(interval)
            if (!isAlive()) {
                return
            }

            val reachable = withContext(Dispatchers.IO) { ping(host, port, timeoutMillis) }
            if (!isOnline()) {
                if (reachable) {
                    onFirstReachable()
                }
                continue
            }

            tracker.record(reachable)?.let { onTransition(it) }
        }
    }

    companion object {
        fun isMinecraftReady(host: String, port: Int, timeoutMillis: Int): Boolean =
            runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), timeoutMillis)
                    socket.soTimeout = timeoutMillis

                    val output = DataOutputStream(socket.getOutputStream())
                    val input = DataInputStream(socket.getInputStream())
                    output.write(buildHandshakePacket(host, port))
                    output.write(byteArrayOf(0x01, 0x00)) // Status request
                    output.flush()

                    readVarInt(input)                // Packet length
                    readVarInt(input) == 0x00        // Packet id 0x00 = status response
                }
            }.getOrDefault(false)

        private fun readVarInt(input: DataInputStream): Int {
            var value = 0
            var position = 0
            while (true) {
                val byte = input.readByte().toInt()
                value = value or ((byte and 0x7F) shl position)
                if (byte and 0x80 == 0) break
                position += 7
                if (position >= 35) error("VarInt too large")
            }
            return value
        }
    }
}
