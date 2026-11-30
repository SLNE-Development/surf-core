package dev.slne.surf.core.velocity.maintenance

import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.common.error.SurfErrorReporter
import dev.slne.surf.core.velocity.maintenance.redis.event.MaintenanceMessageRedisEvent
import dev.slne.surf.core.velocity.maintenance.redis.listener.event.MaintenanceRedisListener
import dev.slne.surf.redis.RedisApi
import dev.slne.surf.redis.event.RedisEvent
import dev.slne.surf.redis.sync.set.SyncSet
import dev.slne.surf.redis.sync.value.SyncValue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.*

/**
 * The maintenance state of the network, shared by every proxy through Redis (`maintenance:global`,
 * `maintenance:servers`, the same keys as the former plugin) on surf-core's one Redis connection.
 */
object MaintenanceService {
    private lateinit var _globalState: SyncValue<Boolean>
    private lateinit var _serverMaintenanceSet: SyncSet<String>

    private val scope = CoroutineScope(
        Dispatchers.Default + SupervisorJob() + SurfErrorReporter.coroutineHandler("maintenance")
    )
    private val countdownJobs = mutableMapOf<String?, Job>()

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
        _serverMaintenanceSet.add(serverName)
    }

    fun disableServer(serverName: String) {
        cancelCountdown(serverName)
        _serverMaintenanceSet.remove(serverName)
    }

    /** Seeds the server set from the local state file when Redis lost it (e.g. after a flush). */
    fun seedServers(serverNames: Collection<String>) {
        if (_serverMaintenanceSet.size() == 0) {
            serverNames.forEach { _serverMaintenanceSet.add(it) }
        }
    }

    fun startGlobalCountdown(seconds: Long, onEnable: suspend () -> Unit) {
        cancelCountdown(null)
        countdownJobs[null] = scope.launch {
            runCountdown(seconds, null, onEnable)
        }

        broadcastCountdownMessage(seconds, null)
    }

    fun startServerCountdown(serverName: String, seconds: Long, onEnable: suspend () -> Unit) {
        cancelCountdown(serverName)
        countdownJobs[serverName] = scope.launch {
            runCountdown(seconds, serverName, onEnable)
        }

        broadcastCountdownMessage(seconds, serverName)
    }

    fun cancelCountdown(key: String?) {
        countdownJobs.remove(key)?.cancel()
    }

    fun hasActiveCountdown(key: String?): Boolean = countdownJobs[key]?.isActive == true

    fun snapshotServerStates(): Set<String> = _serverMaintenanceSet.snapshot()

    fun shutdown() {
        scope.cancel()
    }

    private suspend fun runCountdown(seconds: Long, key: String?, onEnable: suspend () -> Unit) {
        var remaining = seconds

        while (remaining > 0) {
            if (shouldNotify(remaining, seconds)) {
                broadcastCountdownMessage(remaining, key)
            }
            delay(1.seconds)
            remaining--
        }

        onEnable()
    }

    private fun shouldNotify(remainingSeconds: Long, totalSeconds: Long): Boolean {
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

    private fun broadcastCountdownMessage(seconds: Long, server: String?) =
        publish(MaintenanceMessageRedisEvent(MaintenanceMessageRedisEvent.Type.COUNTDOWN, server, seconds))

    /** Tells every player of the network that the countdown for [server] (`null`: global) was cancelled. */
    fun broadcastCancelled(server: String?) =
        publish(MaintenanceMessageRedisEvent(MaintenanceMessageRedisEvent.Type.CANCELLED, server))

    @Suppress("DeferredResultUnused")
    fun publish(event: RedisEvent) {
        redisApi.publishEvent(event)
    }
}
