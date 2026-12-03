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

        var enabling = false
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
            for (feature in features) {
                feature.onLoad()
            }

            SurfCoreClient.connectRedis()

            // The core (first feature) registers this proxy in its onEnable, before any other
            // feature enables, and dispatches network joins and quits to the enabled features.
            CoreVelocityFeature.useFeatures(features)
            enabling = true
            for (feature in features) {
                feature.onEnable()
            }

            SurfCoreClient.start(container.scope)

            VelocityAdminCommand.register(features)

            // Last: only now may the network send players here.
            CoreVelocityFeature.markRunning()
        } catch (e: Exception) {
            // Velocity logs a failing event handler and keeps running; a proxy without surf-core
            // (no join gates, not in the registry) must not accept players. The shutdown event
            // disables what was enabled and closes the connections.
            if (!enabling) features = emptyList()
            logger.error("surf-core failed to start; shutting the proxy down", e)
            proxy.shutdown()
        }
    }

    @Subscribe
    suspend fun onProxyShutdown(event: ProxyShutdownEvent) {
        runShutdownSteps {
            for (feature in features.asReversed()) {
                step("feature ${feature.id}") { feature.onDisable() }
            }
            step("surf-core connections") { SurfCoreClient.disable() }
            step("error reporting") { VelocityErrorReporting.shutdown() }
        }
    }

    companion object {
        lateinit var instance: SurfCoreVelocityPlugin
            private set
    }
}
