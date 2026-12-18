package dev.slne.surf.core.paper.essentials

import dev.slne.surf.api.paper.SurfApiPaper
import dev.slne.surf.api.paper.event.register
import dev.slne.surf.api.paper.extensions.pluginManager
import dev.slne.surf.api.paper.packet.SurfPaperPacketApi
import dev.slne.surf.core.paper.PaperFeature
import dev.slne.surf.core.paper.essentials.command.essentialsAdminActions
import dev.slne.surf.core.core.client.essentials.config.RestartConfigFile
import dev.slne.surf.core.paper.essentials.handler.SignVisualHandler
import dev.slne.surf.core.api.feature.SurfFeatures
import dev.slne.surf.core.api.join.JoinRequirements
import dev.slne.surf.core.paper.essentials.listener.CanvasListener
import dev.slne.surf.core.paper.essentials.listener.RestartRequirement
import dev.slne.surf.core.paper.essentials.listener.WorldLockListener
import dev.slne.surf.core.paper.essentials.handler.LegacySignVisualHandler
import dev.slne.surf.core.paper.essentials.service.EssentialsKeys
import dev.slne.surf.core.paper.essentials.service.GodService
import dev.slne.surf.core.paper.essentials.service.SpectateService
import dev.slne.surf.core.paper.essentials.service.WorldService
import dev.slne.surf.core.paper.essentials.service.lastLocationService
import dev.slne.surf.core.paper.monitoring.EssentialsCommandMetrics
import dev.slne.surf.core.paper.plugin
import org.bukkit.Bukkit
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.Inventory

/**
 * The former surf-essentials Paper plugin. Its void world generator is now the default world
 * generator of [dev.slne.surf.core.paper.SurfCorePaperPlugin].
 */
object PaperEssentialsFeature : PaperFeature {
    override val name = "essentials"
    override val switchable = true

    override suspend fun onLoad() {
        RestartConfigFile.init()
    }

    override suspend fun onEnable() {
        EssentialsCommandMetrics.track { PaperCommandManager.registerAll() }
        PaperListenerManager.registerAll()
        SurfPaperPacketApi.registerPacketLoreListener(plugin, EssentialsKeys.SIGNED_BY.key, SignVisualHandler)
        SurfPaperPacketApi.registerPacketLoreListener(plugin, EssentialsKeys.SIGNED_BY.legacy, LegacySignVisualHandler)
        Bukkit.getWorlds().forEach(WorldService::migrateKeys)

        if (SurfApiPaper.isCanvasMc) {
            CanvasListener.register()
        } else {
            WorldLockListener.register()
        }

        if (SurfFeatures.isEnabled(JoinRequirements.FEATURE)) {
            JoinRequirements.register(RestartRequirement.ID, RestartRequirement)
        }
    }

    override suspend fun onDisable() {
        JoinRequirements.unregister(RestartRequirement.ID)
    }

    /**
     * Moves the essentials data surf-core 3.0.x wrote under `surf-core-paper:*` on the player and
     * the items in their inventory and ender chest (see [EssentialsKeys]), takes `/god` away from
     * a player who switched it on for themselves and lost its permission since, and ends a
     * `/spectate` the player left during. Runs on the player's thread.
     */
    override fun onPlayerJoin(event: PlayerJoinEvent) {
        val player = event.player
        EssentialsKeys.FLY.migrate(player.persistentDataContainer)
        migrateItems(player.inventory)
        migrateItems(player.enderChest)
        GodService.checkPermission(player)
        SpectateService.restore(player)
    }

    override fun onPlayerQuit(event: PlayerQuitEvent) {
        lastLocationService.forget(event.player.uniqueId)
    }

    private fun migrateItems(inventory: Inventory) {
        for (slot in 0 until inventory.size) {
            val item = inventory.getItem(slot) ?: continue
            if (EssentialsKeys.ITEM_GROUPS.none { it.needsMigration(item.persistentDataContainer) }) continue
            EssentialsKeys.migrateItem(item)
            inventory.setItem(slot, item)
        }
    }

    override fun adminActions() = essentialsAdminActions()

    /** Whether surf-freebuild runs (is enabled) right now; it handles special items itself then. */
    fun isSurvivalServer() = pluginManager.isPluginEnabled(FREEBUILD_PLUGIN)

    /**
     * Whether surf-freebuild is installed on this server, for the commands registered while
     * surf-core starts: surf-freebuild depends on surf-core and is enabled after it, so
     * [isSurvivalServer] is still false then, and `/makespecial` took over freebuild's own.
     */
    fun hasSurvivalPlugin() = pluginManager.getPlugin(FREEBUILD_PLUGIN) != null

    private const val FREEBUILD_PLUGIN = "surf-freebuild-paper"
}
