package dev.slne.surf.core.core.common.queue.queue

import com.github.benmanes.caffeine.cache.Caffeine
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.api.core.util.runAtFixedRate
import dev.slne.surf.api.core.util.withAutoCloseOnRemoval
import dev.slne.surf.core.core.common.queue.QueueSystem
import dev.slne.surf.core.core.common.queue.redis.redisApi
import dev.slne.surf.redis.libs.redisson.api.options.KeysScanOptions
import java.lang.AutoCloseable
import java.time.Duration
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds
import dev.slne.surf.core.core.common.server.SurfServerService
import dev.slne.surf.redis.codec.UUIDCodec
import java.util.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.future.await
import kotlinx.coroutines.cancel
import kotlinx.coroutines.reactive.collect

/**
 * Creates, caches and periodically discovers the queues stored in Redis.
 *
 * Discovery skips the empty queues of servers the server registry does not know (a stopped or
 * renamed server, a test server): nobody can be sent there and nobody waits, so this node does not
 * keep a ticking queue for them. A queue object not used for [QUEUE_REFRESH_INTERVAL_SECONDS] × 4
 * seconds expires; asking for the queue ([getQueueByName]) creates it again.
 */
object RedisQueueService : AutoCloseable {
    const val QUEUE_REFRESH_INTERVAL_SECONDS = 30
    private val log = logger()

    private val queues = Caffeine.newBuilder()
        .expireAfterAccess(Duration.ofSeconds(QUEUE_REFRESH_INTERVAL_SECONDS * 4L))
        .withAutoCloseOnRemoval { key, _, cause ->
            log.atInfo().log("Queue removed from cache: key=%s, cause=%s", key, cause)
        }
        .build<String, AbstractQueue> { serverName ->
            QueueSystem.createQueue(serverName).also { queue ->
                if (queue is AbstractTickableQueue) {
                    queue.startTicking()
                }
            }
        }

    /** Created by [startRefreshing], so the service can start again after [close]. */
    private var scope: CoroutineScope? = null
    private var refreshJob: Job? = null

    /** The queue of the server named [serverName], created if it does not exist yet. */
    fun getQueueByName(serverName: String): AbstractQueue = queues.get(serverName)
    fun getAll(): Collection<AbstractQueue> = queues.asMap().values

    fun delete(serverName: String) = queues.invalidate(serverName)

    suspend fun fetchFromRedis() {
        redisApi.redissonReactive.keys
            .getKeys(
                KeysScanOptions.defaults()
                    .pattern(RedisQueueKeys.EPOCH_MS_KEY_PATTERN)
            ).map(::extractServerName)
            .collect { serverName ->
                if (isTracked(serverName)) getQueueByName(serverName)
            }
    }

    /** Whether discovery keeps a queue object for [serverName], see [RedisQueueService]. */
    private suspend fun isTracked(serverName: String): Boolean {
        val registered = SurfServerService.getServerByName(serverName) != null
        if (registered) return true

        val waiting = redisApi.redisson
            .getScoredSortedSet<UUID>(RedisQueueKeys(serverName).entriesKey, UUIDCodec.INSTANCE)
            .sizeAsync().await()
        return shouldTrack(registered, waiting)
    }

    /** A queue is worth tracking while its server is known or someone still waits in it. */
    internal fun shouldTrack(serverRegistered: Boolean, waiting: Int) = serverRegistered || waiting > 0

    @Synchronized
    fun startRefreshing() {
        require(refreshJob == null) { "Refresh job already started" }
        val scope = QueueSystem.queueScheduler.createServiceScope().also { scope = it }
        refreshJob = scope.runAtFixedRate(QUEUE_REFRESH_INTERVAL_SECONDS.seconds) {
            try {
                fetchFromRedis()
            } catch (e: Exception) {
                if (e is CancellationException) throw e

                log.atWarning()
                    .withCause(e)
                    .log("Failed to refresh queues from Redis")
            }
        }
    }

    private fun extractServerName(key: String) = key
        .replaceFirst(RedisQueueKeys.QUEUE_PREFIX, "")
        .replaceFirst(RedisQueueKeys.EPOCH_MS_SUFFIX, "")

    @Synchronized
    override fun close() {
        scope?.cancel("RedisQueueService closed")
        scope = null
        refreshJob = null
        queues.invalidateAll()
    }
}
