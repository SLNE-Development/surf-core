package dev.slne.surf.core.minestom

import dev.slne.surf.core.minestom.command.commandArgumentScope
import kotlinx.coroutines.cancelChildren
import dev.slne.surf.api.minestom.plugin.SurfMinestomPlugin
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.feature.FeatureSwitches
import dev.slne.surf.core.core.common.config.ConfigIdentity
import dev.slne.surf.core.minestom.config.ConfigMinestomFeature
import dev.slne.surf.core.minestom.core.surfServerConfig
import dev.slne.surf.core.minestom.bitmap.BitmapMinestomFeature
import dev.slne.surf.core.minestom.chat.ChatMinestomFeature
import dev.slne.surf.core.minestom.clan.ClanMinestomFeature
import dev.slne.surf.core.minestom.command.MinestomAdminCommand
import dev.slne.surf.core.minestom.contentcreator.ContentCreatorMinestomFeature
import dev.slne.surf.core.minestom.core.CoreMinestomFeature
import dev.slne.surf.core.minestom.error.MinestomErrorReporting
import dev.slne.surf.core.minestom.join.JoinMinestomFeature
import dev.slne.surf.core.minestom.friends.FriendsMinestomFeature
import dev.slne.surf.core.minestom.i18n.I18nMinestomFeature
import dev.slne.surf.core.minestom.minimap.MinimapMinestomFeature
import dev.slne.surf.core.minestom.monitoring.MinestomMonitoringFeature
import dev.slne.surf.core.minestom.nametag.NametagMinestomFeature
import dev.slne.surf.core.minestom.player.MinestomPlayerConnectListener
import dev.slne.surf.core.minestom.playtime.PlaytimeMinestomFeature
import dev.slne.surf.core.minestom.profile.ProfileMinestomFeature
import dev.slne.surf.core.minestom.queue.QueueMinestomFeature
import dev.slne.surf.core.minestom.settings.SettingsMinestomFeature
import dev.slne.surf.core.minestom.tab.TabMinestomFeature
import dev.slne.surf.core.minestom.transaction.TransactionMinestomFeature
import dev.slne.surf.core.minestom.vanish.VanishMinestomFeature
import dev.slne.surf.core.core.common.util.runShutdownSteps

/**
 * The single Minestom plugin of surf-core. It hosts every feature and drives their lifecycle in
 * dependency order: core → … → chat → friends → clan → contentcreator → nametag → tab (disabled
 * in reverse order). The core (former surf-core) comes first: every other feature uses its server
 * and player registry.
 */
object SurfCoreMinestomPlugin : SurfMinestomPlugin() {
    private val allFeatures: List<MinestomFeature> = listOf(
        CoreMinestomFeature,
        ConfigMinestomFeature,
        I18nMinestomFeature,
        JoinMinestomFeature,
        SettingsMinestomFeature,
        TransactionMinestomFeature,
        PlaytimeMinestomFeature,
        ChatMinestomFeature,
        FriendsMinestomFeature,
        ClanMinestomFeature,
        ContentCreatorMinestomFeature,
        VanishMinestomFeature,
        NametagMinestomFeature,
        TabMinestomFeature,
        ProfileMinestomFeature,
        MinimapMinestomFeature,
        QueueMinestomFeature,
        BitmapMinestomFeature,
        dev.slne.surf.core.minestom.essentials.EssentialsMinestomFeature,
        MinestomMonitoringFeature,
    )

    /** The features running on this server, see [FeatureSwitches]. Empty until decided. */
    private var features: List<MinestomFeature> = emptyList()

    override suspend fun onLoad() {
        // First, so everything from here on (including other plugins) is captured.
        MinestomErrorReporting.install(dataDirectory)
        // Logs to Loki and the metrics endpoint, named after this server's config.yml.
        MinestomMonitoringFeature.install()

        try {
            load()
        } catch (e: Exception) {
            // surf-api does not call onDisable after a failed load, and closes this plugin's class
            // loader: give back everything that was opened so far, then let surf-api report it.
            logger.error("surf-core failed to load; closing what it opened", e)
            features = emptyList()
            runShutdownSteps {
                if (SurfCoreClient.isRedisConnected) {
                    step("unregister server") { CoreMinestomFeature.onDisable() }
                }
                step("surf-core connections") { SurfCoreClient.disable() }
                step("error reporting") { MinestomErrorReporting.shutdown() }
            }
            throw e
        }
    }

    private suspend fun load() {
        // The one RabbitMQ/Redis connection every feature shares, see SurfCoreClient.
        SurfCoreClient.load(dataDirectory)
        SurfCoreClient.connectRabbit()

        // The config store decides which features run here (from its cache file when the
        // microservice is not reachable yet), so it starts before any feature loads.
        ConfigStore.start(ConfigIdentity(surfServerConfig.serverName, surfServerConfig.serverCategory), dataDirectory)
        val decision = FeatureSwitches.load(allFeatures.map { it.descriptor }, dataDirectory)
        features = allFeatures.filter { it.id in decision.enabled }

        // Features register everything Redis needs here, before Redis is frozen.
        for (feature in features) {
            feature.onLoad()
        }

        SurfCoreClient.connectRedis()

        // Registered (as starting) right after connecting and still while loading: other plugins
        // (e.g. the lobby) may rely on this server existing in the network once surf-core has loaded.
        CoreMinestomFeature.registerServer()
        // The plugin scope ends with this plugin (the server-wide minestomScope does not).
        SurfCoreClient.start(scope)

        // The core verifies each player's session first, then hands joins and quits to every feature.
        MinestomPlayerConnectListener.dispatchTo(features)
    }

    override suspend fun onEnable() {
        for (feature in features) {
            feature.onEnable()
        }

        MinestomAdminCommand.register(features)

        // Last: only now may the network send players here.
        CoreMinestomFeature.markRunning()
    }

    override suspend fun onDisable() {
        runShutdownSteps {
            for (feature in features.asReversed()) {
                step("feature ${feature.id}") { feature.onDisable() }
            }
            step("command argument lookups") { commandArgumentScope.coroutineContext.cancelChildren() }
            step("surf-core connections") { SurfCoreClient.disable() }
            step("error reporting") { MinestomErrorReporting.shutdown() }
        }
    }
}
