package dev.slne.surf.core.velocity.maintenance

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.velocity.maintenance.redis.event.MaintenanceKickRedisEvent
import dev.slne.surf.core.velocity.maintenance.redis.event.MaintenanceMessageRedisEvent
import dev.slne.surf.core.velocity.maintenance.redis.event.MaintenanceServerKickRedisEvent
import dev.slne.surf.core.velocity.maintenance.redis.listener.event.MaintenanceRedisListener
import dev.slne.surf.monitoring.error.SurfErrorReporter
import dev.slne.surf.redis.RedisApi
import dev.slne.surf.redis.event.RedisEvent
import dev.slne.surf.redis.sync.map.SyncMap
import dev.slne.surf.redis.sync.set.SyncSet
import dev.slne.surf.redis.sync.value.SyncValue
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.*
import kotlinx.serialization.Serializable

/**
 * The maintenance state of the network, shared by every proxy through Redis (`maintenance:global`,
 * `maintenance:servers`, the same keys as the former plugin) on surf-core's one Redis connection.
 *
 * Countdowns are shared too (`maintenance:countdowns`): every proxy sees them for `status`,
 * `cancel` and `disable`, announces them to its own players, and the first proxy to claim a due
 * countdown switches maintenance on. They survive the restart of the proxy that started them.
 */
object MaintenanceService {
    private val log = logger()

    /** Key of the global countdown in [countdowns] (server names never contain `*`). */
    private const val GLOBAL_KEY = "*"

    /** A countdown due for longer than this when it is first seen (every proxy was down) is dropped. */
    private const val STALE_COUNTDOWN_MS = 60_000L

    private lateinit var _globalState: SyncValue<Boolean>
    private lateinit var _serverMaintenanceSet: SyncSet<String>
    private lateinit var _initialized: SyncValue<Boolean>
    private lateinit var countdowns: SyncMap<String, MaintenanceCountdown>

    private val scope = CoroutineScope(
        Dispatchers.Default + SupervisorJob() + SurfErrorReporter.coroutineHandler("maintenance")
    )

    /** Per countdown key: the last remaining seconds this proxy announced to its players. */
    private val announced = ConcurrentHashMap<String, Long>()

    @Volatile
    private var ticker: Job? = null

    private val redisApi: RedisApi get() = SurfCoreClient.redisApi

    val globalEnabled: Boolean get() = _globalState.get()

    fun isServerEnabled(serverName: String): Boolean = serverName in _serverMaintenanceSet

    /**
     * Registers the state and the event listener on the shared Redis connection; call from the
     * load phase, before it connects. [globalDefault] is what an empty `maintenance:global` reads as.
     */
    fun register(globalDefault: Boolean) {
        redisApi.subscribeToEvents(MaintenanceRedisListener)
        _globalState = redisApi.createSyncValue(id = "maintenance:global", defaultValue = globalDefault, ttl = 365.days)
        _serverMaintenanceSet = redisApi.createSyncSet(id = "maintenance:servers", ttl = 365.days)
        _initialized = redisApi.createSyncValue(id = "maintenance:initialized", defaultValue = false, ttl = 365.days)
        countdowns = redisApi.createSyncMap(id = "maintenance:countdowns", ttl = 365.days)
    }

    /**
     * Calls [onChange] whenever the maintenance state changes, here or on another proxy.
     */
    fun onStateChange(onChange: () -> Unit) {
        _globalState.addListener { onChange() }
        _serverMaintenanceSet.addListener { onChange() }
    }

    fun enableGlobal() {
        cancelCountdown(null)
        _globalState.set(true)
    }

    fun disableGlobal() {
        cancelCountdown(null)
        _globalState.set(false)
    }

    fun enableServer(serverName: String) {
        cancelCountdown(serverName)
        _initialized.set(true)
        _serverMaintenanceSet.add(serverName)
    }

    fun disableServer(serverName: String) {
        cancelCountdown(serverName)
        _initialized.set(true)
        _serverMaintenanceSet.remove(serverName)
    }

    /**
     * Seeds the server set from the local state file, only when Redis lost the maintenance state
     * (e.g. after a flush): an empty set is the normal state, the `maintenance:initialized` marker
     * tells the two apart.
     */
    fun seedServers(serverNames: Collection<String>) {
        val toSeed = MaintenanceSeed.serversToSeed(
            initialized = _initialized.get(),
            redisServers = _serverMaintenanceSet.snapshot(),
            fileServers = serverNames,
        )
        if (toSeed.isNotEmpty()) {
            log.atWarning().log("Maintenance state missing in Redis; restoring servers %s from the local file", toSeed)
        }
        toSeed.forEach { _serverMaintenanceSet.add(it) }
        _initialized.set(true)
    }

    fun startGlobalCountdown(seconds: Long) = startCountdown(null, seconds)

    fun startServerCountdown(serverName: String, seconds: Long) = startCountdown(serverName, seconds)

    private fun startCountdown(server: String?, seconds: Long) {
        val now = System.currentTimeMillis()
        countdowns[keyOf(server)] = MaintenanceCountdown(server, now, now + seconds * 1000)
    }

    fun cancelCountdown(server: String?) {
        countdowns.remove(keyOf(server))
    }

    fun hasActiveCountdown(server: String?): Boolean = countdowns.containsKey(keyOf(server))

    fun snapshotServerStates(): Set<String> = _serverMaintenanceSet.snapshot()

    /** Starts announcing and running the shared countdowns on this proxy. */
    fun startCountdowns() {
        ticker = scope.launch {
            while (isActive) {
                try {
                    tickCountdowns()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log.atWarning().withCause(e).log("Failed to process maintenance countdowns")
                }
                delay(1.seconds)
            }
        }
    }

    fun shutdown() {
        ticker?.cancel()
        scope.cancel()
    }

    private suspend fun tickCountdowns() {
        val now = System.currentTimeMillis()
        val current = countdowns.snapshot()
        announced.keys.retainAll(current.keys)

        for ((key, countdown) in current) {
            val remaining = countdown.remainingSeconds(now)
            if (remaining > 0) {
                val last = announced.put(key, remaining)
                countdown.announcement(last, remaining)?.let {
                    MaintenanceRedisListener.announceCountdown(countdown.server, it)
                }
                continue
            }

            // Due: the proxy that removes it switches maintenance on, for the whole network.
            if (!countdowns.removeIfEqualsAndAwait(key, countdown)) continue
            announced.remove(key)

            if (now - countdown.enableAt > STALE_COUNTDOWN_MS) {
                log.atWarning().log("Dropped the maintenance countdown for %s: overdue since %d", key, countdown.enableAt)
                continue
            }

            activate(countdown.server)
        }
    }

    /** Switches maintenance on for [server] (`null`: the network) and moves everyone without bypass off. */
    fun activate(server: String?) {
        if (server == null) {
            enableGlobal()
            publish(MaintenanceKickRedisEvent())
        } else {
            enableServer(server)
            publish(MaintenanceServerKickRedisEvent(server))
        }
    }

    /** Tells every player of the network that the countdown for [server] (`null`: global) was cancelled. */
    fun broadcastCancelled(server: String?) =
        publish(MaintenanceMessageRedisEvent(MaintenanceMessageRedisEvent.Type.CANCELLED, server))

    @Suppress("DeferredResultUnused")
    fun publish(event: RedisEvent) {
        redisApi.publishEvent(event)
    }

    private fun keyOf(server: String?) = server ?: GLOBAL_KEY
}

/** A maintenance countdown for [server] (`null`: the network), started at [startedAt], due at [enableAt]. */
@Serializable
data class MaintenanceCountdown(val server: String?, val startedAt: Long, val enableAt: Long) {
    val totalSeconds: Long get() = ((enableAt - startedAt) / 1000).coerceAtLeast(1)

    /** Whole seconds left at [now], rounded up; `0` once due. */
    fun remainingSeconds(now: Long): Long = ((enableAt - now + 999) / 1000).coerceAtLeast(0)

    /**
     * What to announce now that [remaining] seconds are left and [lastSeen] were left on the
     * previous check (`null`: first seen, which announces the start): the announcement threshold
     * passed in between, or `null`.
     */
    fun announcement(lastSeen: Long?, remaining: Long): Long? {
        if (lastSeen == null) return remaining
        if (remaining >= lastSeen) return null
        return (remaining until lastSeen).filter { shouldNotify(it, totalSeconds) }.maxOrNull()
    }

    companion object {
        /** Whether [remainingSeconds] of a countdown of [totalSeconds] is announced. */
        fun shouldNotify(remainingSeconds: Long, totalSeconds: Long): Boolean {
            val thresholds = mutableSetOf<Long>()

            var current = totalSeconds
            while (current > 600) {
                current /= 2
                thresholds.add(current)
            }

            val finerSteps = listOf(300L, 180L, 120L, 60L, 30L, 15L, 10L, 5L, 3L, 2L, 1L)
            thresholds.addAll(finerSteps.filter { it < totalSeconds })

            return remainingSeconds in thresholds
        }
    }
}

/** Which servers the local state file may restore into Redis. */
object MaintenanceSeed {
    fun serversToSeed(initialized: Boolean, redisServers: Set<String>, fileServers: Collection<String>): Set<String> =
        if (initialized || redisServers.isNotEmpty()) emptySet() else fileServers.toSet()
}
