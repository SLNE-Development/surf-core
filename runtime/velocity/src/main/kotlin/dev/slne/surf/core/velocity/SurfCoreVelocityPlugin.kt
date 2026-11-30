package dev.slne.surf.core.velocity

import com.github.shynixn.mccoroutine.velocity.SuspendingPluginContainer
import com.google.inject.Inject
import com.velocitypowered.api.event.EventManager
import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent
import com.velocitypowered.api.plugin.PluginContainer
import com.velocitypowered.api.plugin.annotation.DataDirectory
import com.velocitypowered.api.proxy.ProxyServer
import dev.slne.surf.core.core.client.SurfPlayerClient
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
import dev.slne.surf.core.velocity.premium.PremiumVelocityFeature
import dev.slne.surf.core.velocity.queue.QueueVelocityFeature
import dev.slne.surf.core.velocity.settings.SettingsVelocityFeature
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
        ClanVelocityFeature,
        FriendsVelocityFeature,
        ConnectionVelocityFeature,
        QueueVelocityFeature,
        MaintenanceVelocityFeature,
        PremiumVelocityFeature,
    )

    /** The features running on this proxy, see [FeatureSwitches]. Decided on initialization. */
    private var features: List<VelocityFeature> = emptyList()

    init {
        instance = this
        // First, so everything from here on (including other plugins) is captured.
        VelocityErrorReporting.install(proxy, dataPath)
        suspendingPluginContainer.initialize(this)

        // surf-core registered the proxy while being constructed, before any plugin initialises.
        CoreVelocityFeature.bootstrap()
    }

    @Subscribe
    suspend fun onProxyInitialization(event: ProxyInitializeEvent) {
        eventManager.register(this, VelocityErrorReporting.Listener)

        // One shared surf-player RabbitMQ/Redis connection for every social feature, see
        // SurfPlayerClient. The core's own surf-core connections were opened in the constructor.
        SurfPlayerClient.load(dataPath)
        SurfPlayerClient.connectRabbit()

        // The config store decides which features run here (from its cache file when the
        // microservice is not reachable yet), so it starts before any feature loads.
        ConfigStore.start(ConfigIdentity(surfServerConfig.serverName, surfServerConfig.serverCategory), dataPath)
        val decision = FeatureSwitches.load(allFeatures.map { it.descriptor }, dataPath)
        features = allFeatures.filter { it.id in decision.enabled }

        // Features register everything Redis needs here, before Redis is frozen.
        for (feature in features) {
            feature.onLoad()
        }

        SurfPlayerClient.connectRedis()

        for (feature in features) {
            feature.onEnable()
        }

        VelocityAdminCommand.register(features)
    }

    @Subscribe
    suspend fun onProxyShutdown(event: ProxyShutdownEvent) {
        for (feature in features.asReversed()) {
            try {
                feature.onDisable()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error("Failed to disable feature '${feature.id}'", e)
            }
        }

        SurfPlayerClient.disable()
        VelocityErrorReporting.shutdown()
    }

    companion object {
        lateinit var instance: SurfCoreVelocityPlugin
            private set
    }
}
