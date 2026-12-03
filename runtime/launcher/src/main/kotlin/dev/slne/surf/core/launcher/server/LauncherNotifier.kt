package dev.slne.surf.core.launcher.server

import dev.slne.surf.core.launcher.server.platform.ServerPlatform
import dev.slne.surf.redis.RedisApi
import dev.slne.surf.redis.StandaloneRedisInstance
import dev.slne.surf.redis.event.RedisEvent
import java.nio.file.Files
import java.nio.file.Path
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The launcher's optional Redis connection, used only for the network notifications (start,
 * online, crashed, unreachable). It is never a precondition of the server start:
 *
 * - it connects in the background once the surf-redis plugin folder of the platform exists (on a
 *   fresh server the plugin creates it during the first start);
 * - a failed connection is logged and the server keeps running without notifications;
 * - [publish] waits a short moment for a pending connection, then drops the event.
 */
class LauncherNotifier(
    private val pluginsPath: Path,
    private val platform: () -> ServerPlatform?,
    private val log: (String) -> Unit
) {
    private val connected = CompletableDeferred<RedisApi?>()
    @Volatile
    private var instance: StandaloneRedisInstance? = null

    @Volatile
    private var redisApi: RedisApi? = null
    private var connectJob: Job? = null

    /** While no surf-redis folder exists there is nothing to wait for. */
    @Volatile
    private var waitingForConfig = true

    fun connectInBackground(scope: CoroutineScope) {
        connectJob = scope.launch {
            val configPath = awaitRedisConfigPath()
            waitingForConfig = false
            try {
                val api = runInterruptible {
                    val redisInstance = StandaloneRedisInstance("surf-core-launcher", configPath)
                    instance = redisInstance
                    redisInstance.create()
                    RedisApi.create().also(RedisApi::freezeAndConnect)
                }
                redisApi = api
                connected.complete(api)
                log("Redis connected ($configPath)")
            } catch (exception: CancellationException) {
                connected.complete(null)
                throw exception
            } catch (exception: Throwable) {
                connected.complete(null)
                log(
                    "Redis is not available, network notifications are off: " +
                            (exception.message ?: exception::class.simpleName)
                )
            }
        }
    }

    /**
     * Publishes [event] if Redis is connected, or becomes connected within [wait] while a connection
     * attempt is running; never throws.
     */
    suspend fun publish(event: RedisEvent, wait: Duration = DEFAULT_WAIT): Boolean {
        val api = if (waitingForConfig && !connected.isCompleted) {
            null
        } else {
            withTimeoutOrNull(wait) { connected.await() }
        } ?: return false

        return try {
            api.publishEvent(event)
            true
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            log("Could not publish ${event::class.simpleName}: ${exception.message ?: exception::class.simpleName}")
            false
        }
    }

    /** Disconnects; every step on its own, failures are only logged. */
    fun close() {
        connectJob?.cancel()
        if (!connected.isCompleted) {
            connected.complete(null)
        }

        runCatching { redisApi?.disconnect() }
            .onFailure { log("Redis disconnect failed: ${it.message ?: it::class.simpleName}") }
        runCatching { instance?.shutdown() }
            .onFailure { log("Redis shutdown failed: ${it.message ?: it::class.simpleName}") }
    }

    private suspend fun awaitRedisConfigPath(): Path {
        var announced = false
        while (true) {
            findRedisConfigPath()?.let { return it }
            if (!announced) {
                log(
                    "Waiting for the surf-redis plugin folder in $pluginsPath " +
                            "(network notifications start once it exists)"
                )
                announced = true
            }
            delay(5.seconds)
        }
    }

    private fun findRedisConfigPath(): Path? {
        val candidates = platform()?.let(::listOf) ?: ServerPlatform.entries
        return candidates
            .map { pluginsPath.resolve(it.redisPluginDirectory) }
            .firstOrNull(Files::isDirectory)
    }

    companion object {
        val DEFAULT_WAIT = 5.seconds
    }
}
