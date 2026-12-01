package dev.slne.surf.core.core.common.monitoring

import dev.slne.surf.core.core.common.coreRedisKey
import dev.slne.surf.monitoring.MonitoringEnvironment
import dev.slne.surf.monitoring.MonitoringIdentity
import dev.slne.surf.redis.RedisApi
import dev.slne.surf.redis.libs.redisson.api.RMap
import dev.slne.surf.redis.libs.redisson.client.codec.StringCodec
import java.net.InetAddress
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * The scrape targets of the network (Prometheus HTTP service discovery, docs/monitoring.md).
 *
 * Every process with a metrics endpoint announces itself in the Redis hash [KEY] (server name →
 * [Target] as JSON) and refreshes the entry every [HEARTBEAT_SECONDS]; on a clean shutdown it
 * removes it. The microservice serves the hash as `GET /monitoring/targets`; entries without a
 * heartbeat for [STALE_AFTER_MILLIS] are left out (a crashed server stays a target long enough
 * for the "server down" alert).
 */
object MetricsTargets {
    val KEY = coreRedisKey("monitoring", "targets")
    const val HEARTBEAT_SECONDS = 30L
    const val STALE_AFTER_MILLIS = 10 * 60 * 1000L

    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    data class Target(
        val address: String,
        val network: String,
        val platform: String,
        val server: String,
        val category: String,
        val lastSeen: Long,
    )

    private var heartbeat: ScheduledExecutorService? = null
    private var announced: Pair<RMap<String, String>, String>? = null

    private fun map(redis: RedisApi): RMap<String, String> = redis.redisson.getMap(KEY, StringCodec.INSTANCE)

    /** The address this process announces: [MonitoringEnvironment.metricsAddress] or its own IP and [port]. */
    fun defaultAddress(environment: MonitoringEnvironment, port: Int): String =
        environment.metricsAddress
            ?: "${runCatching { InetAddress.getLocalHost().hostAddress }.getOrNull() ?: "127.0.0.1"}:$port"

    /** Announces [identity] at [address] and keeps the entry fresh until [withdraw]. */
    @Synchronized
    fun announce(redis: RedisApi, identity: MonitoringIdentity, address: String) {
        withdraw()
        val map = map(redis)
        val write = {
            val target = Target(address, identity.network, identity.platform, identity.server, identity.category, System.currentTimeMillis())
            map.fastPut(identity.server, json.encodeToString(Target.serializer(), target))
        }
        announced = map to identity.server
        heartbeat = Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "surf-core-metrics-target").apply { isDaemon = true }
        }.also { executor ->
            executor.scheduleWithFixedDelay({ runCatching { write() } }, 0, HEARTBEAT_SECONDS, TimeUnit.SECONDS)
        }
    }

    /** Stops the heartbeat and removes this process's entry. */
    @Synchronized
    fun withdraw() {
        heartbeat?.shutdownNow()
        heartbeat = null
        val (map, server) = announced ?: return
        announced = null
        runCatching { map.fastRemove(server) }
    }

    /** The current targets, stale ones left out. */
    fun read(redis: RedisApi, now: Long = System.currentTimeMillis()): List<Target> =
        parse(map(redis).readAllMap(), now)

    fun parse(entries: Map<String, String>, now: Long): List<Target> = entries.values
        .mapNotNull { runCatching { json.decodeFromString(Target.serializer(), it) }.getOrNull() }
        .filter { now - it.lastSeen <= STALE_AFTER_MILLIS }
        .sortedBy { it.server }

    /** [targets] in Prometheus' HTTP SD format: one target group per server with its labels. */
    fun serviceDiscovery(targets: List<Target>): JsonArray = buildJsonArray {
        for (target in targets) {
            add(buildJsonObject {
                putJsonArray("targets") { add(JsonPrimitive(target.address)) }
                putJsonObject("labels") {
                    put("network", target.network)
                    put("platform", target.platform)
                    put("server", target.server)
                    put("category", target.category)
                }
            })
        }
    }
}
