package dev.slne.surf.core.core.client.server

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.core.client.player.PlayerSessionLifecycle
import dev.slne.surf.core.core.common.player.PlayerSession
import dev.slne.surf.core.core.common.player.PlayerSessionService
import dev.slne.surf.core.core.common.server.ServerLiveness
import dev.slne.surf.core.core.common.server.SurfServerService
import dev.slne.surf.core.core.common.util.rethrowIfCancelled
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Keeps this process's registry entry alive and cleans up after nodes that are gone:
 *
 * - every [ServerLiveness.HEARTBEAT_INTERVAL] the own entry is rewritten in full with a fresh
 *   heartbeat (PSE-04), which also restores it after Redis lost it (PSE-12);
 * - on start and every 10 minutes the server is recorded in the persistent catalog
 *   ([ServerCatalog], API-03), retried every beat while the microservice is unreachable;
 * - every third beat interval [RegistryReaper] removes entries of dead nodes and closes the
 *   sessions they owned through [PlayerSessionLifecycle.disconnect] (PSE-05). Every node does this;
 *   the compare-and-set of the session store lets exactly one of them close each session, record
 *   the leave and announce it. Reaping runs in its own coroutine: closing sessions calls the
 *   microservice, which must never delay the own heartbeat.
 *
 * Started by [ServerLifecycle.registerStarting], stopped by [ServerLifecycle.unregister] before
 * the entry is removed.
 */
object ServerHeartbeat {
    private val log = logger()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var job: Job? = null

    @Volatile
    private var catalogJob: Job? = null

    @Volatile
    private var reapJob: Job? = null

    private val CATALOG_TIMEOUT = 10.seconds
    private val CATALOG_INTERVAL = 10.minutes

    /** How many sessions [closeSessions] closes at the same time. */
    private const val CLOSE_PARALLELISM = 16

    fun start(ownName: String) {
        if (job != null) return
        val reaper = RegistryReaper(ownName)
        catalogJob = scope.launch { registerInCatalog() }
        reapJob = scope.launch {
            // a loop: the next reap starts only once the previous one is done
            while (isActive) {
                delay(ServerLiveness.HEARTBEAT_INTERVAL * 3)
                try {
                    reap(reaper)
                } catch (e: Exception) {
                    rethrowIfCancelled(e)
                    log.atWarning().withCause(e).log("Reaping the server registry failed")
                }
            }
        }
        job = scope.launch {
            while (isActive) {
                delay(ServerLiveness.HEARTBEAT_INTERVAL)
                try {
                    SurfServerService.heartbeat()
                } catch (e: Exception) {
                    rethrowIfCancelled(e)
                    log.atWarning().withCause(e).log("Server heartbeat failed")
                }
            }
        }
    }

    suspend fun stop() {
        catalogJob?.cancelAndJoin()
        catalogJob = null
        reapJob?.cancelAndJoin()
        reapJob = null
        job?.cancelAndJoin()
        job = null
    }

    /**
     * Records this server in the catalog on start and every 10 minutes (last seen), retrying every
     * heartbeat interval while the microservice is unreachable. Its own coroutine, so a slow or
     * absent microservice never delays the heartbeat.
     */
    private suspend fun registerInCatalog() {
        while (true) {
            val own = SurfServerService.ownServer
            val saved = own != null && withTimeoutOrNull(CATALOG_TIMEOUT) { ServerCatalog.register(own) } == true
            delay(if (saved) CATALOG_INTERVAL else ServerLiveness.HEARTBEAT_INTERVAL)
        }
    }

    private suspend fun reap(reaper: RegistryReaper) {
        val now = System.currentTimeMillis()
        val heartbeats = SurfServerService.heartbeats()
        if (!reaper.trustsView(heartbeats, now)) {
            log.atFine().log("Not reaping: no other node of the registry looks alive from here")
            return
        }

        for (name in reaper.deadEntries(heartbeats, now)) {
            log.atWarning().log("Removing %s from the server registry: no heartbeat for %s", name, ServerLiveness.REAP_AFTER)
            SurfServerService.removeEntry(name)
        }

        val ghosts = reaper.ghostSessions(PlayerSessionService.sessions, heartbeats, now)
        if (ghosts.isNotEmpty()) closeSessions(ghosts, "their proxy or server is gone")
    }

    /**
     * Closes [sessions] (compare-and-set, announces and records the leave), up to
     * [CLOSE_PARALLELISM] at a time, each bounded by the leave record's timeout; a failure of one
     * does not stop the others. Also used on start for the sessions a previous run of this node
     * left.
     */
    suspend fun closeSessions(sessions: Collection<PlayerSession>, why: String) {
        val closed = AtomicInteger()
        val permits = Semaphore(CLOSE_PARALLELISM)
        coroutineScope {
            for (session in sessions) {
                launch {
                    permits.withPermit {
                        try {
                            if (PlayerSessionLifecycle.disconnect(session)) closed.incrementAndGet()
                        } catch (e: Exception) {
                            rethrowIfCancelled(e)
                            log.atWarning().withCause(e).log("Failed to close the session of %s", session.uuid)
                        }
                    }
                }
            }
        }
        if (closed.get() > 0) log.atInfo().log("Closed %d of %d player sessions: %s", closed.get(), sessions.size, why)
    }
}
