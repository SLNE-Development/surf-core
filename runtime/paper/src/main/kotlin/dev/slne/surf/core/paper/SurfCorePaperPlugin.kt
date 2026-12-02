package dev.slne.surf.core.paper

import com.github.shynixn.mccoroutine.folia.SuspendingJavaPlugin
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.feature.FeatureSwitches
import dev.slne.surf.core.core.common.config.ConfigIdentity
import dev.slne.surf.core.paper.config.PaperConfigFeature
import dev.slne.surf.core.paper.core.surfServerConfig
import dev.slne.surf.core.paper.bitmap.PaperBitmapFeature
import dev.slne.surf.core.paper.chat.PaperChatFeature
import dev.slne.surf.core.paper.clan.PaperClanFeature
import dev.slne.surf.core.paper.command.PaperAdminCommand
import dev.slne.surf.core.paper.commandcontrol.PaperCommandControlFeature
import dev.slne.surf.core.paper.contentcreator.PaperContentCreatorFeature
import dev.slne.surf.core.paper.core.PaperCoreBootstrap
import dev.slne.surf.core.paper.core.PaperCoreFeature
import dev.slne.surf.core.paper.player.PlayerConnectListener
import dev.slne.surf.core.paper.deathmessages.PaperDeathMessagesFeature
import dev.slne.surf.core.paper.error.PaperErrorReporting
import dev.slne.surf.core.paper.essentials.PaperEssentialsFeature
import dev.slne.surf.core.paper.essentials.util.world.generator.VoidWorldGenerator
import dev.slne.surf.core.paper.friends.PaperFriendsFeature
import dev.slne.surf.core.paper.i18n.PaperI18nFeature
import dev.slne.surf.core.paper.minimap.PaperMinimapFeature
import dev.slne.surf.core.paper.nametag.PaperNametagFeature
import dev.slne.surf.core.paper.playtime.PaperPlaytimeFeature
import dev.slne.surf.core.paper.profile.PaperProfileFeature
import dev.slne.surf.core.paper.queue.PaperQueueFeature
import dev.slne.surf.core.paper.settings.PaperSettingsFeature
import dev.slne.surf.core.paper.tab.PaperTabFeature
import dev.slne.surf.core.paper.transaction.PaperTransactionFeature
import dev.slne.surf.core.paper.vanish.PaperVanishFeature
import dev.slne.surf.core.paper.discordlink.PaperDiscordLinkFeature
import dev.slne.surf.core.paper.join.PaperJoinFeature
import dev.slne.surf.core.paper.monitoring.PaperMonitoringFeature
import java.util.logging.Level
import org.bukkit.generator.ChunkGenerator
import org.bukkit.plugin.java.JavaPlugin

val plugin get() = JavaPlugin.getPlugin(SurfCorePaperPlugin::class.java)

class SurfCorePaperPlugin : SuspendingJavaPlugin() {

    /**
     * Load/enable order. The core (former surf-core) comes first: every other feature uses its
     * server and player registry. Translations come next, so every feature finds its texts. Clan
     * hooks into chat; nametag and tab hook into clan and
     * content creator, so dependencies come first. Disabling happens in reverse order.
     */
    private val allFeatures: List<PaperFeature> = listOf(
        PaperCoreFeature,
        PaperConfigFeature,
        PaperI18nFeature,
        PaperJoinFeature,
        PaperSettingsFeature,
        // Before playtime: its paychecks are paid in the default currency.
        PaperTransactionFeature,
        PaperPlaytimeFeature,
        PaperVanishFeature,
        PaperChatFeature,
        PaperFriendsFeature,
        PaperClanFeature,
        PaperContentCreatorFeature,
        PaperNametagFeature,
        PaperTabFeature,
        PaperProfileFeature,
        PaperMinimapFeature,
        PaperQueueFeature,
        PaperEssentialsFeature,
        PaperCommandControlFeature,
        PaperBitmapFeature,
        PaperDiscordLinkFeature,
        PaperDeathMessagesFeature,
        PaperMonitoringFeature,
    )

    /** The features running on this server, see [FeatureSwitches]. */
    private lateinit var features: List<PaperFeature>

    override suspend fun onLoadAsync() {
        // The one surf-core RabbitMQ/Redis connection every feature shares, see SurfCoreClient.
        SurfCoreClient.load(dataPath)
        SurfCoreClient.connectRabbit()

        // The config store decides which features run here (from its cache file when the
        // microservice is not reachable yet), so it starts before any feature loads.
        ConfigStore.start(ConfigIdentity(surfServerConfig.serverName, surfServerConfig.serverCategory), dataPath)
        val decision = FeatureSwitches.load(allFeatures.map { it.descriptor }, dataPath)
        features = allFeatures.filter { it.name in decision.enabled }

        // Features register everything Redis needs here, before Redis is frozen.
        for (feature in features) {
            feature.onLoad()
        }

        SurfCoreClient.connectRedis()

        // Right after connecting, so plugins loading after surf-core find this server.
        PaperCoreBootstrap.registerServer()

        PlayerConnectListener.features = features
    }

    override suspend fun onEnableAsync() {
        PaperErrorReporting.enable(this)

        for (feature in features) {
            feature.onEnable()
        }

        PaperAdminCommand.register(features)
    }

    override suspend fun onDisableAsync() {
        for (feature in features.asReversed()) {
            try {
                feature.onDisable()
            } catch (e: Exception) {
                logger.log(Level.SEVERE, "Failed to disable feature ${feature.name}", e)
            }
        }

        SurfCoreClient.disable()
        PaperErrorReporting.shutdown()
    }

    /** essentials' void generator, used for worlds whose generator is set to this plugin. */
    override fun getDefaultWorldGenerator(worldName: String, id: String?): ChunkGenerator =
        VoidWorldGenerator
}
