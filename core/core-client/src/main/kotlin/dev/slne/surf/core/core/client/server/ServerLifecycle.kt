package dev.slne.surf.core.core.client.server

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.api.server.state.SurfServerState
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.common.server.SurfServerService
import dev.slne.surf.core.core.common.util.rethrowIfCancelled
import dev.slne.surf.core.launcher.api.redis.ServerLifecycleRedisEvent
import dev.slne.surf.core.launcher.api.redis.ServerLifecycleRedisEvent.Phase
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.withTimeout

/**
 * The registry side of a server's or proxy's life, the same on every platform:
 *
 * 1. [registerStarting] right after Redis is connected, still while loading (other plugins may
 *    rely on this server existing once surf-core has loaded): state `STARTING`, start event.
 * 2. [markRunning] after the *last* feature is enabled: state `RUNNING`, online event. Only then
 *    queues and transfers send players here.
 * 3. [unregister] in the core feature's `onDisable`: stopping event, state `STOPPING`, removal.
 *    These writes are awaited (with a timeout): Redis is closed right afterwards and nobody
 *    could retry them.
 *
 * Under the surf-core launcher ([launchedByCore]) the launcher publishes the start and online
 * events itself, so the server does not.
 */
object ServerLifecycle {
    private val log = logger()

    /**
     * The system property older launchers set on `java …` commands. Same value as
     * `LauncherConstants.PROPERTY_LAUNCHED_BY_CORE` (launcher-api is not a dependency of
     * core-client).
     */
    const val LAUNCHED_BY_CORE_PROPERTY = "LAUNCHED_BY_CORE"

    /**
     * The environment variable the launcher sets for every command, start scripts included. Same
     * value as `LauncherConstants.ENV_LAUNCHED_BY_CORE`.
     */
    const val LAUNCHED_BY_CORE_ENV = "SURF_LAUNCHED_BY_CORE"

    /** How long each shutdown write may take before it is given up. */
    val SHUTDOWN_WRITE_TIMEOUT: Duration = 3.seconds

    /**
     * Whether the surf-core launcher started this process (it fires start and online events), the
     * same check as `LauncherConstants.isLaunchedByCore()`.
     */
    val launchedByCore: Boolean
        get() = System.getProperty(LAUNCHED_BY_CORE_PROPERTY) != null ||
                !System.getenv(LAUNCHED_BY_CORE_ENV).isNullOrBlank()

    /** Adds [server] (state `STARTING`) to the registry and fires the start event. */
    fun registerStarting(server: CommonSurfServer) {
        if (!launchedByCore) publish(server, Phase.STARTING)
        SurfServerService.addServer(server)
    }

    /**
     * Whether the launcher announces this process as online. Only launchers that set
     * [LAUNCHED_BY_CORE_ENV] do that for every platform; older ones (system property only) announce
     * online only for Paper, at its "For help" line. Same check as
     * `LauncherConstants.launcherAnnouncesOnline()`.
     */
    val launcherAnnouncesOnline: Boolean
        get() = !System.getenv(LAUNCHED_BY_CORE_ENV).isNullOrBlank()

    /**
     * Sets [server] to `RUNNING` and fires the online event unless [onlineAnnouncedByLauncher];
     * after every feature is enabled. Velocity and Minestom pass [launcherAnnouncesOnline], since
     * older launchers never announce them.
     */
    fun markRunning(server: CommonSurfServer, onlineAnnouncedByLauncher: Boolean = launchedByCore) {
        SurfServerService.changeState(server, SurfServerState.RUNNING)
        if (!onlineAnnouncedByLauncher) publish(server, Phase.ONLINE)
    }

    /**
     * Fires the stopping event, sets [server] to `STOPPING` and removes it from the registry,
     * waiting for each write (at most [SHUTDOWN_WRITE_TIMEOUT] each). A failed step is logged and
     * the next one still runs.
     */
    suspend fun unregister(server: CommonSurfServer) {
        awaitStep("stopping event of ${server.name}") {
            SurfCoreClient.redisApi.publishEvent(ServerLifecycleRedisEvent(server.name, Phase.STOPPING)).await()
        }
        awaitStep("state STOPPING of ${server.name}") { SurfServerService.changeStateAndAwait(server, SurfServerState.STOPPING) }
        awaitStep("removal of ${server.name}") { SurfServerService.removeServerAndAwait(server) }
    }

    private fun publish(server: CommonSurfServer, phase: Phase) {
        SurfCoreClient.redisApi.publishEvent(ServerLifecycleRedisEvent(server.name, phase))
    }

    private suspend fun awaitStep(name: String, step: suspend () -> Unit) {
        try {
            withTimeout(SHUTDOWN_WRITE_TIMEOUT) { step() }
        } catch (e: Exception) {
            rethrowIfCancelled(e)
            log.atWarning().log("Shutdown: %s failed (%s)", name, e.toString())
        }
    }
}
