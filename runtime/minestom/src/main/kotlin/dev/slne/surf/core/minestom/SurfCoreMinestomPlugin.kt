package dev.slne.surf.core.minestom

import dev.slne.surf.api.minestom.extension.addListener
import dev.slne.surf.api.minestom.plugin.SurfMinestomPlugin
import dev.slne.surf.core.core.client.SurfPlayerClient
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
import dev.slne.surf.core.minestom.nametag.NametagMinestomFeature
import dev.slne.surf.core.minestom.playtime.PlaytimeMinestomFeature
import dev.slne.surf.core.minestom.profile.ProfileMinestomFeature
import dev.slne.surf.core.minestom.queue.QueueMinestomFeature
import dev.slne.surf.core.minestom.settings.SettingsMinestomFeature
import dev.slne.surf.core.minestom.tab.TabMinestomFeature
import kotlinx.coroutines.CancellationException
import net.minestom.server.event.player.PlayerDisconnectEvent
import net.minestom.server.event.player.PlayerSpawnEvent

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
        PlaytimeMinestomFeature,
        ChatMinestomFeature,
        FriendsMinestomFeature,
        ClanMinestomFeature,
        ContentCreatorMinestomFeature,
        NametagMinestomFeature,
        TabMinestomFeature,
        ProfileMinestomFeature,
        MinimapMinestomFeature,
        QueueMinestomFeature,
        BitmapMinestomFeature,
        dev.slne.surf.core.minestom.essentials.EssentialsMinestomFeature,
    )

    /** The features running on this server, see [FeatureSwitches]. */
    private lateinit var features: List<MinestomFeature>

    override suspend fun onLoad() {
        // First, so everything from here on (including other plugins) is captured.
        MinestomErrorReporting.install(dataDirectory)

        // One shared surf-player RabbitMQ/Redis connection for every social feature, see
        // SurfPlayerClient. The core feature opens surf-core's own connections in its onLoad.
        SurfPlayerClient.load(dataDirectory)
        SurfPlayerClient.connectRabbit()

        // The config store decides which features run here (from its cache file when the
        // microservice is not reachable yet), so it starts before any feature loads.
        ConfigStore.start(ConfigIdentity(surfServerConfig.serverName, surfServerConfig.serverCategory), dataDirectory)
        val decision = FeatureSwitches.load(allFeatures.map { it.descriptor }, dataDirectory)
        features = allFeatures.filter { it.id in decision.enabled }

        // Features register everything Redis needs here, before Redis is frozen.
        for (feature in features) {
            feature.onLoad()
        }
    }

    override suspend fun onEnable() {
        SurfPlayerClient.connectRedis()

        for (feature in features) {
            feature.onEnable()
        }

        MinestomAdminCommand.register(features)
        registerPlayerConnectionListeners()
    }

    override suspend fun onDisable() {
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
        MinestomErrorReporting.shutdown()
    }

    private fun registerPlayerConnectionListeners() {
        eventNode.addListener<PlayerSpawnEvent> { event ->
            if (!event.isFirstSpawn) return@addListener

            forEachFeature("join") { it.onPlayerJoin(event.player) }
        }

        eventNode.addListener<PlayerDisconnectEvent> { event ->
            forEachFeature("quit") { it.onPlayerQuit(event.player) }
        }
    }

    /**
     * Runs [action] for every feature; a failing feature does not keep the others from running.
     */
    private inline fun forEachFeature(event: String, action: (MinestomFeature) -> Unit) {
        for (feature in features) {
            try {
                action(feature)
            } catch (e: Exception) {
                logger.error("Feature '${feature.id}' failed to handle a player $event", e)
            }
        }
    }
}
