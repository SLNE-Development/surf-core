package dev.slne.surf.core.velocity

import com.github.shynixn.mccoroutine.velocity.SuspendingPluginContainer
import com.github.shynixn.mccoroutine.velocity.scope
import com.google.inject.Inject
import com.velocitypowered.api.event.EventManager
import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent
import com.velocitypowered.api.plugin.PluginContainer
import com.velocitypowered.api.plugin.annotation.DataDirectory
import com.velocitypowered.api.proxy.ProxyServer
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.feature.FeatureSwitches
import dev.slne.surf.core.core.common.config.ConfigIdentity
import dev.slne.surf.core.velocity.config.ConfigVelocityFeature
import dev.slne.surf.core.velocity.core.surfServerConfig
import dev.slne.surf.core.velocity.clan.ClanVelocityFeature
import dev.slne.surf.core.velocity.command.VelocityAdminCommand
import dev.slne.surf.core.velocity.connection.ConnectionVelocityFeature
import dev.slne.surf.core.velocity.core.CoreVelocityFeature
import dev.slne.surf.core.velocity.error.VelocityErrorReporting
import dev.slne.surf.core.velocity.friends.FriendsVelocityFeature
import dev.slne.surf.core.velocity.i18n.I18nVelocityFeature
import dev.slne.surf.core.velocity.join.VelocityJoinFeature
import dev.slne.surf.core.velocity.maintenance.MaintenanceVelocityFeature
import dev.slne.surf.core.velocity.monitoring.VelocityMonitoringFeature
import dev.slne.surf.core.velocity.premium.PremiumVelocityFeature
import dev.slne.surf.core.velocity.queue.QueueVelocityFeature
import dev.slne.surf.core.velocity.settings.SettingsVelocityFeature
import dev.slne.surf.core.velocity.transaction.TransactionVelocityFeature
import dev.slne.surf.core.core.common.util.runShutdownSteps
import java.nio.file.Path
import kotlinx.coroutines.CancellationException
import org.slf4j.Logger

val plugin get() = SurfCoreVelocityPlugin.instance

/**
 * The single Velocity plugin of surf-core. It hosts every feature that has a proxy side and
 * forwards the plugin lifecycle to them.
 */
class SurfCoreVelocityPlugin @Inject constructor(
    val proxy: ProxyServer,
    val eventManager: EventManager,
    val container: PluginContainer,
    val logger: Logger,
    @param:DataDirectory val dataPath: Path,
    suspendingPluginContainer: SuspendingPluginContainer
) {
    /**
     * The core (former surf-core) comes first: every other feature uses its server and player
     * registry. Disabling happens in reverse order.
     */
    private val allFeatures: List<VelocityFeature> = listOf(
        CoreVelocityFeature,
        ConfigVelocityFeature,
        I18nVelocityFeature,
        VelocityJoinFeature,
        SettingsVelocityFeature,
        TransactionVelocityFeature,
        ClanVelocityFeature,
        FriendsVelocityFeature,
        ConnectionVelocityFeature,
        QueueVelocityFeature,
        MaintenanceVelocityFeature,
        PremiumVelocityFeature,
        VelocityMonitoringFeature,
    )

    /** The features running on this proxy, see [FeatureSwitches]. Decided on initialization. */
    private var features: List<VelocityFeature> = emptyList()

    /**
     * The features whose [VelocityFeature.onEnable] ran (completed or failed halfway); only they
     * are disabled again, in reverse order.
     */
    @Volatile
    private var enabledFeatures: List<VelocityFeature> = emptyList()

    init {
        instance = this
        // First, so everything from here on (including other plugins) is captured.
        VelocityErrorReporting.install(proxy, dataPath)
        suspendingPluginContainer.initialize(this)

        // Only reads config.yml (the proxy's identity); connections open on proxy initialization.
        CoreVelocityFeature.loadServerConfiguration()
        // As soon as the proxy's name is known: logs to Loki and the metrics endpoint.
        VelocityMonitoringFeature.install()
    }

    @Subscribe
    suspend fun onProxyInitialization(event: ProxyInitializeEvent) {
        eventManager.register(this, VelocityErrorReporting.Listener)

        try {
            // The one RabbitMQ/Redis connection of surf-core, shared by every feature, see
            // SurfCoreClient.
            SurfCoreClient.load(dataPath)
            SurfCoreClient.connectRabbit()

            // The config store decides which features run here (from its cache file when the
            // microservice is not reachable yet), so it starts before any feature loads.
            ConfigStore.start(ConfigIdentity(surfServerConfig.serverName, surfServerConfig.serverCategory), dataPath)
            val decision = FeatureSwitches.load(allFeatures.map { it.descriptor }, dataPath)
            features = allFeatures.filter { it.id in decision.enabled }

            // Features register everything Redis needs here, before Redis is frozen.
            features = features.filter { feature -> runPhase(feature, "load") { feature.onLoad() } }
            if (shuttingDown) return

            try {
                SurfCoreClient.connectRedis()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return failStartup("Redis could not be connected", e)
            }

            // The core (first feature) registers this proxy in its onEnable, before any other
            // feature enables, and dispatches network joins and quits to the enabled features.
            CoreVelocityFeature.useFeatures(features)
            features = features.filter { feature ->
                // Recorded before onEnable: a feature that fails halfway (e.g. the core after it
                // registered this proxy) is still disabled on shutdown to undo what it did.
                if (!shuttingDown) enabledFeatures = enabledFeatures + feature
                runPhase(feature, "enable") { feature.onEnable() }
            }
            if (shuttingDown) return
            CoreVelocityFeature.useFeatures(features)

            SurfCoreClient.start(container.scope)

            VelocityAdminCommand.register(features)

            // Last: only now may the network send players here.
            CoreVelocityFeature.markRunning()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Velocity logs a failing event handler and keeps running; a proxy without surf-core
            // (no join gates, not in the registry) must not accept players. The shutdown event
            // disables what was enabled and closes the connections.
            failStartup("surf-core failed to start", e)
        }
    }

    @Volatile
    private var shuttingDown = false

    /**
     * Runs one start phase of [feature]. A failing feature is left out (`false`); if it is one this
     * proxy must not run without ([CRITICAL_FEATURES]: the session core and the join gates), the
     * proxy shuts down instead of accepting players without them.
     */
    private suspend fun runPhase(feature: VelocityFeature, phase: String, block: suspend () -> Unit): Boolean {
        if (shuttingDown) return false
        return try {
            block()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (feature.id in CRITICAL_FEATURES) {
                failStartup("Feature '${feature.id}' failed to $phase", e)
            } else {
                logger.error("Feature '${feature.id}' failed to $phase; it stays off on this proxy", e)
            }
            false
        }
    }

    private fun failStartup(reason: String, cause: Exception) {
        if (shuttingDown) return
        shuttingDown = true
        logger.error("$reason; shutting the proxy down rather than running it without its access control", cause)
        proxy.shutdown()
    }

    @Subscribe
    suspend fun onProxyShutdown(event: ProxyShutdownEvent) {
        runShutdownSteps {
            // Only the features whose onEnable ran, in reverse order.
            for (feature in enabledFeatures.asReversed()) {
                step("feature ${feature.id}") { feature.onDisable() }
            }
            step("surf-core connections") { SurfCoreClient.disable() }
            step("error reporting") { VelocityErrorReporting.shutdown() }
        }
    }

    companion object {
        lateinit var instance: SurfCoreVelocityPlugin
            private set

        /** Features without which this proxy must not accept players. */
        private val CRITICAL_FEATURES = setOf("core", "config", "join", "maintenance")
    }
}
