package dev.slne.surf.core.microservice.monitoring

import dev.slne.surf.core.core.common.coreRedisKey
import dev.slne.surf.core.core.common.monitoring.ConnectionProbe
import dev.slne.surf.core.core.common.monitoring.MetricsTargets
import dev.slne.surf.core.core.common.player.PlayerSession
import dev.slne.surf.core.microservice.clan.db.table.ClansTable
import dev.slne.surf.core.microservice.friends.db.table.FriendshipsTable
import dev.slne.surf.core.microservice.player.table.SurfPlayersTable
import dev.slne.surf.core.microservice.shrieker.table.ReportsTable
import dev.slne.surf.database.DatabaseApi
import dev.slne.surf.database.libs.io.r2dbc.pool.ConnectionPool
import dev.slne.surf.database.libs.io.r2dbc.pool.PoolMetrics
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.eq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.greaterEq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.selectAll
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import dev.slne.surf.monitoring.MonitoringRuntime
import dev.slne.surf.monitoring.metrics.MetricsHttpServer
import dev.slne.surf.monitoring.metrics.SurfMetrics
import dev.slne.surf.redis.RedisApi
import dev.slne.surf.redis.sync.map.SyncMap
import io.micrometer.core.instrument.Tags
import java.lang.reflect.Modifier
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The microservice's part of monitoring (docs/monitoring.md): network totals (players by server
 * and proxy, registered servers), counts from the database (players, clans, friendships, open
 * reports), the database pool, Redis and database round trips, the RabbitMQ connection state and
 * the service discovery `GET /monitoring/targets` (Prometheus HTTP SD) on the metrics endpoint.
 */
object MicroserviceMonitoring {
    private val log = Logger.getLogger("surf-core-monitoring")

    private var sessions: SyncMap<UUID, PlayerSession>? = null
    private var scope: CoroutineScope? = null

    /** Counts read from the database every [DATABASE_SAMPLE] (name → value). */
    private val databaseCounts = ConcurrentHashMap<String, Double>()

    @Volatile
    private var rabbitConnected = false

    private val playersByServer = SurfMetrics.gaugeFamily("network.players.server", "backend")
    private val playersByProxy = SurfMetrics.gaugeFamily("network.players.proxy", "proxy")
    private val serversByPlatform = SurfMetrics.gaugeFamily("network.servers", "kind")

    private val NETWORK_SAMPLE = 15.seconds
    private val DATABASE_SAMPLE = 5.minutes

    /** Creates the player-session map; call before Redis is frozen. */
    fun registerRedis(redis: RedisApi) {
        sessions = redis.createSyncMap<UUID, PlayerSession>(coreRedisKey("player", "players"))
    }

    /** Starts the gauges and the service discovery; call once Redis and the database are up. */
    fun start(redis: RedisApi, database: DatabaseApi) {
        MonitoringRuntime.route("/monitoring/targets") {
            MetricsHttpServer.Response(
                MetricsHttpServer.JSON,
                MetricsTargets.serviceDiscovery(MetricsTargets.read(redis)).toString(),
            )
        }

        SurfMetrics.gauge("network.players.online") { sessions?.size() }
        SurfMetrics.gauge("network.unique.addresses") { sessions?.snapshot()?.values?.mapNotNullTo(HashSet()) { it.ipAddress }?.size }
        SurfMetrics.gauge("unique.players.today") { databaseCounts["unique_today"] }
        SurfMetrics.gauge("players.new.today") { databaseCounts["new_today"] }
        SurfMetrics.gauge("players.registered") { databaseCounts["players"] }
        SurfMetrics.gauge("clans.total") { databaseCounts["clans"] }
        SurfMetrics.gauge("friendships.total") { databaseCounts["friendships"] }
        SurfMetrics.gauge("reports.open") { databaseCounts["reports_open"] }
        SurfMetrics.gauge("redis.connected") { if (runCatching { redis.redisson.isShutdown }.getOrDefault(true)) 0 else 1 }
        SurfMetrics.gauge("rabbitmq.connected") { if (rabbitConnected) 1 else 0 }

        val pool = findPool(database)
        if (pool == null) {
            log.info("No R2DBC connection pool found, the database pool is not monitored")
        } else {
            fun metric(read: (PoolMetrics) -> Int) = { pool.metrics.map { read(it) }.orElse(null) }
            SurfMetrics.gauge("db.pool.connections", Tags.of("state", "acquired"), metric { it.acquiredSize() })
            SurfMetrics.gauge("db.pool.connections", Tags.of("state", "idle"), metric { it.idleSize() })
            SurfMetrics.gauge("db.pool.connections", Tags.of("state", "pending"), metric { it.pendingAcquireSize() })
            SurfMetrics.gauge("db.pool.connections", Tags.of("state", "allocated"), metric { it.allocatedSize() })
            SurfMetrics.gauge("db.pool.max", value = metric { it.maxAllocatedSize })
            SurfMetrics.gauge("db.pool.max.pending", value = metric { it.maxPendingAcquireSize })
        }

        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineName("surf-core-monitoring")).also {
            it.launch {
                while (isActive) {
                    sampleDatabase()
                    delay(DATABASE_SAMPLE)
                }
            }
            it.launch {
                while (isActive) {
                    runCatching { sampleNetwork(redis) }.onFailure { e -> log.log(Level.FINE, "Sampling the network failed", e) }
                    delay(NETWORK_SAMPLE)
                }
            }
            ConnectionProbe("redis") {
                withContext(Dispatchers.IO) { redis.redisson.getBucket<Any>(PROBE_KEY).isExists }
            }.start(it)
            ConnectionProbe("database") {
                suspendTransaction { SurfPlayersTable.selectAll().limit(1).count() }
            }.start(it)
        }
    }

    /** Players per server and proxy (from the sessions) and registered servers per platform. */
    private fun sampleNetwork(redis: RedisApi) {
        val all = sessions?.snapshot()?.values?.toList() ?: return
        playersByServer.update(all.groupingBy { it.currentServerName ?: "none" }.eachCount())
        playersByProxy.update(all.groupingBy { it.currentProxyName ?: "none" }.eachCount())
        serversByPlatform.update(MetricsTargets.read(redis).groupingBy { it.platform }.eachCount())
    }

    /** Every count of [databaseCounts], each timed as `surf_core_db_query_seconds{query}`. */
    private suspend fun sampleDatabase() {
        val midnight = OffsetDateTime.of(LocalDate.now(ZoneOffset.UTC).atStartOfDay(), ZoneOffset.UTC)
        count("unique_today") { SurfPlayersTable.selectAll().where { SurfPlayersTable.lastSeen greaterEq midnight }.count() }
        count("new_today") { SurfPlayersTable.selectAll().where { SurfPlayersTable.firstSeen greaterEq midnight }.count() }
        count("players") { SurfPlayersTable.selectAll().count() }
        count("clans") { ClansTable.selectAll().count() }
        // Every friendship is stored once per direction.
        count("friendships") { FriendshipsTable.selectAll().count() / 2 }
        count("reports_open") { ReportsTable.selectAll().where { ReportsTable.resolved eq false }.count() }
    }

    private suspend fun count(name: String, query: suspend () -> Long) {
        val timer = SurfMetrics.timer("db.query", Tags.of("query", name))
        val start = System.nanoTime()
        try {
            databaseCounts[name] = suspendTransaction { query() }.toDouble()
            timer.record(System.nanoTime() - start, java.util.concurrent.TimeUnit.NANOSECONDS)
        } catch (e: Exception) {
            SurfMetrics.counter("db.query.failures", Tags.of("query", name)).increment()
            log.log(Level.FINE, "Counting $name failed", e)
        }
    }

    /** RabbitMQ connected (after `freezeAndConnect`) or disconnected (shutdown). */
    fun rabbitConnected(connected: Boolean) {
        rabbitConnected = connected
    }

    fun stop() {
        scope?.cancel()
        scope = null
    }

    /** A key that never exists: reading it is the cheapest round trip to Redis. */
    private const val PROBE_KEY = "surf-core:monitoring:probe"

    /**
     * The connection pool behind [database]: surf-database does not expose it, so the object graph
     * is searched (a few levels deep) for it. `null` if not found.
     */
    internal fun findPool(database: Any): ConnectionPool? {
        val seen = Collections.newSetFromMap(IdentityHashMap<Any, Boolean>())
        var level = listOf(database)
        repeat(5) {
            val next = ArrayList<Any>()
            for (value in level) {
                if (value is ConnectionPool) return value
                if (!seen.add(value)) continue
                var type: Class<*>? = value.javaClass
                while (type != null && type != Any::class.java && !type.name.startsWith("java.")) {
                    for (field in type.declaredFields) {
                        if (Modifier.isStatic(field.modifiers) || field.type.isPrimitive) continue
                        val child = runCatching {
                            field.isAccessible = true
                            field.get(value)
                        }.getOrNull() ?: continue
                        next += child
                    }
                    type = type.superclass
                }
            }
            level = next
        }
        return null
    }
}
