package dev.slne.surf.core.core.client.monitoring

import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.config.StoredConfig
import dev.slne.surf.core.core.client.vanish.VanishedPlayers
import dev.slne.surf.core.core.client.queue.metrics.QueueMetrics
import dev.slne.surf.core.core.common.monitoring.ConnectionProbe
import dev.slne.surf.core.core.common.monitoring.CoreMonitoring
import dev.slne.surf.core.core.common.monitoring.FeatureMetrics
import dev.slne.surf.core.core.common.monitoring.MetricsTargets
import dev.slne.surf.monitoring.MonitoringRuntime
import dev.slne.surf.monitoring.error.SurfErrorReporter
import dev.slne.surf.monitoring.loki.LokiOptions
import dev.slne.surf.monitoring.metrics.SurfMetrics
import dev.slne.surf.monitoring.privacy.LogPrivacy
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.spongepowered.configurate.objectmapping.ConfigSerializable

/**
 * The config-store section `monitoring` (docs/monitoring.md). Tunables only: the Loki URL, the
 * metrics port and the token come from the environment.
 */
@ConfigSerializable
data class MonitoringConfig(
    /** Lines per push to Loki. */
    val lokiBatchSize: Int = 500,
    /** Longest wait before a non-full batch is pushed. */
    val lokiFlushMillis: Long = 1_000,
    /** Lines kept while Loki is unreachable; the oldest are dropped beyond that. */
    val lokiBufferSize: Int = 10_000,
    /** Lines below this level are not shipped (`DEBUG`, `INFO`, `WARN`, `ERROR`). */
    val lokiMinimumLevel: String = "INFO",
    /** Loaded chunks, entities and players per world (Paper). */
    val worldMetrics: Boolean = true,
    /** Loggers whose lines are never shipped: exact names, or prefixes ending in `.`. */
    val lokiExcludedLoggers: List<String> = emptyList(),
    /** Removes IP addresses and the arguments of [privateCommands] from shipped lines and error reports' log lines. */
    val lokiRedact: Boolean = true,
    /** Commands whose arguments are never shipped to Loki (private messages, login plugins). */
    val privateCommands: List<String> = LogPrivacy.DEFAULT_PRIVATE_COMMANDS.sorted(),
) {
    fun lokiOptions() = LokiOptions(
        lokiBatchSize, lokiFlushMillis, lokiBufferSize, lokiMinimumLevel,
        lokiExcludedLoggers.toSet(), lokiRedact, privateCommands.toSet(),
    )
}

/**
 * The client side of the `monitoring` feature, shared by Paper, Velocity and Minestom. The
 * platform installs [CoreMonitoring] as early as it knows its name; the feature then applies the
 * config store's tunables ([load]) and announces the scrape target once Redis is up ([enable]).
 */
object MonitoringClient {
    lateinit var stored: StoredConfig<MonitoringConfig>
        private set

    val config: MonitoringConfig
        get() = if (::stored.isInitialized) stored.value else MonitoringConfig()

    suspend fun load() {
        stored = ConfigStore.register(CoreMonitoring.FEATURE)
        MonitoringRuntime.configure(stored.value.lokiOptions())
        stored.onChange { MonitoringRuntime.configure(it.lokiOptions()) }
    }

    /**
     * Announces the scrape target and registers the metrics every platform has. [onlinePlayers]
     * lists the uuids of the players on this server (on a proxy: connected through it).
     */
    fun enable(onlinePlayers: () -> Collection<UUID>) {
        SurfMetrics.playersOnline { onlinePlayers().size }
        FeatureMetrics.vanishedPlayers { onlinePlayers().count(VanishedPlayers::isVanished) }
        val redis = SurfCoreClient.redisApi
        SurfMetrics.gauge("redis.connected") { if (runCatching { redis.redisson.isShutdown }.getOrDefault(true)) 0 else 1 }
        redisProbe?.cancel()
        redisProbe = ConnectionProbe("redis") {
            withContext(Dispatchers.IO) { redis.redisson.getBucket<Any>(PROBE_KEY).isExists }
        }.start(samplerScope)
        CoreMonitoring.announce(redis)
    }

    /**
     * Samples the length of every queue every [QUEUE_SAMPLE_SECONDS] (`surf_core_queue_length`).
     * Started by proxies only: the lengths are read from Redis and the same on every node, so the
     * backends (which own the queues and run their transfers) would only repeat them.
     */
    fun startQueueSampler() {
        queueSampler?.cancel()
        queueSampler = samplerScope.launch {
            while (isActive) {
                val sizes = QueueMetrics.collectQueueSizes()
                // Queues that disappeared are empty, not stale.
                for (queue in queueLengths.keys - sizes.keys) queueLengths[queue] = 0
                for ((queue, length) in sizes) {
                    queueLengths[queue] = length
                    FeatureMetrics.queueLength(queue) { queueLengths[queue] }
                }
                delay(QUEUE_SAMPLE_SECONDS.seconds)
            }
        }
    }

    /** Removes the scrape target (the endpoint and log shipping stop with error reporting, last). */
    fun disable() {
        queueSampler?.cancel()
        queueSampler = null
        redisProbe?.cancel()
        redisProbe = null
        MetricsTargets.withdraw()
    }

    private const val QUEUE_SAMPLE_SECONDS = 15
    private val queueLengths = ConcurrentHashMap<String, Int>()
    private val samplerScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineName("surf-core-monitoring") + SurfErrorReporter.coroutineHandler("monitoring")
    )
    private var queueSampler: Job? = null
    private var redisProbe: Job? = null

    /** A key that never exists: reading it is the cheapest round trip to Redis. */
    const val PROBE_KEY = "surf-core:monitoring:probe"
}
