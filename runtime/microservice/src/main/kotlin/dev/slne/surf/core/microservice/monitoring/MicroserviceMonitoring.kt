package dev.slne.surf.core.microservice.monitoring

import dev.slne.surf.core.core.common.coreRedisKey
import dev.slne.surf.core.core.common.monitoring.MetricsHttpServer
import dev.slne.surf.core.core.common.monitoring.MetricsTargets
import dev.slne.surf.core.core.common.monitoring.SurfMetrics
import dev.slne.surf.core.core.common.monitoring.SurfMonitoring
import dev.slne.surf.core.core.common.player.PlayerSession
import dev.slne.surf.core.microservice.player.table.SurfPlayersTable
import dev.slne.surf.database.DatabaseApi
import dev.slne.surf.database.libs.io.r2dbc.pool.ConnectionPool
import dev.slne.surf.database.libs.io.r2dbc.pool.PoolMetrics
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.greaterEq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.selectAll
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import dev.slne.surf.redis.RedisApi
import dev.slne.surf.redis.sync.map.SyncMap
import io.micrometer.core.instrument.Tags
import java.lang.reflect.Modifier
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.*
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * The microservice's part of monitoring (docs/monitoring.md): network totals, the database pool,
 * the Redis and RabbitMQ connection state and the service discovery `GET /monitoring/targets`
 * (Prometheus HTTP SD) on the metrics endpoint.
 */
object MicroserviceMonitoring {
    private val log = Logger.getLogger("surf-core-monitoring")

    private var sessions: SyncMap<UUID, PlayerSession>? = null
    private var scope: CoroutineScope? = null

    @Volatile
    private var uniqueToday = Double.NaN

    @Volatile
    private var rabbitConnected = false

    /** Creates the player-session map; call before Redis is frozen. */
    fun registerRedis(redis: RedisApi) {
        sessions = redis.createSyncMap<UUID, PlayerSession>(coreRedisKey("player", "players"))
    }

    /** Starts the gauges and the service discovery; call once Redis and the database are up. */
    fun start(redis: RedisApi, database: DatabaseApi) {
        SurfMonitoring.route("/monitoring/targets") {
            MetricsHttpServer.Response(
                MetricsHttpServer.JSON,
                MetricsTargets.serviceDiscovery(MetricsTargets.read(redis)).toString(),
            )
        }

        SurfMetrics.gauge("network.players.online") { sessions?.size() }
        SurfMetrics.gauge("unique.players.today") { uniqueToday }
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
            SurfMetrics.gauge("db.pool.max", value = metric { it.maxAllocatedSize })
        }

        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineName("surf-core-monitoring")).also {
            it.launch {
                while (isActive) {
                    try {
                        uniqueToday = countUniqueToday().toDouble()
                    } catch (e: Exception) {
                        log.log(Level.FINE, "Counting today's players failed", e)
                    }
                    delay(5.minutes)
                }
            }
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

    /** Players seen since midnight (UTC). */
    private suspend fun countUniqueToday(): Long {
        val midnight = OffsetDateTime.of(LocalDate.now(ZoneOffset.UTC).atStartOfDay(), ZoneOffset.UTC)
        return suspendTransaction {
            SurfPlayersTable.selectAll().where { SurfPlayersTable.lastSeen greaterEq midnight }.count()
        }
    }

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
