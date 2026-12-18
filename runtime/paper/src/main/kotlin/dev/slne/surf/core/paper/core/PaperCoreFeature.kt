package dev.slne.surf.core.paper.core

import com.github.shynixn.mccoroutine.folia.scope
import dev.slne.surf.api.paper.event.register
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.api.core.event.SurfEventBus
import dev.slne.surf.core.core.common.server.SurfServerService
import dev.slne.surf.core.core.client.server.ServerLifecycle
import dev.slne.surf.core.paper.PaperFeature
import dev.slne.surf.core.paper.command.registerAdminShortcuts
import dev.slne.surf.core.paper.event.SurfServerEventListener
import dev.slne.surf.core.paper.hub.hubCommand
import dev.slne.surf.core.paper.hub.whereAmICommand
import dev.slne.surf.core.paper.network.networkAdminActions
import dev.slne.surf.core.paper.player.PlayerConnectListener
import dev.slne.surf.core.paper.plugin
import dev.slne.surf.core.paper.server.PaperRedisListener
import dev.slne.surf.core.paper.server.surfServerInformationSyncTask
import dev.slne.surf.core.paper.transfer.TeleportRedisListener
import org.bukkit.Bukkit
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.core.common.server.SurfServerData

/**
 * The former surf-core Paper plugin: server registry, player sessions, `/hub`, `/whereami`,
 * `/surfcore network …` (the former `/lastseen`, `/n…`), transfers. Its bootstrap phase runs in [PaperCoreBootstrap];
 * it is the first feature, so every other feature finds surf-core initialised.
 *
 * Its `config.yml` (server name, display name, category, standalone) stays in the root of the
 * plugin folder.
 */
object PaperCoreFeature : PaperFeature {
    override val name = "core"
    override val switchable = false

    override suspend fun onLoad() {
        SurfEventBus.registerListeners(SurfServerEventListener)

        val redis = SurfCoreClient.redisApi
        redis.subscribeToEvents(TeleportRedisListener)
        redis.subscribeToEvents(PaperRedisListener)
    }

    override suspend fun onEnable() {
        PaperPermissionRegistrar.enable()

        whereAmICommand()
        hubCommand()
        // the former /nlist, /ninfo, … as shortcuts of /surfcore network
        registerAdminShortcuts(adminSubtrees())

        PlayerConnectListener.register()
        PlayerConnectListener.closeStaleStandaloneSessions()

        SurfServerService.updateOwn { (it as SurfServerData).copy(maxPlayers = Bukkit.getMaxPlayers()) }

        surfServerInformationSyncTask.start()
        SurfCoreClient.start(plugin.scope)
    }

    /**
     * Sets this server to `RUNNING` and announces it; called by the plugin after the last feature
     * is enabled, so nobody sends players here before every feature is ready.
     */
    fun markRunning() {
        ServerLifecycle.markRunning(SurfCoreApi.currentServer())
    }

    override suspend fun onDisable() {
        surfServerInformationSyncTask.stop()
        // Standalone: nobody else closes the sessions of the players still online.
        PlayerConnectListener.closeStandaloneSessions()
        ServerLifecycle.unregister(SurfCoreApi.currentServer())
        SurfEventBus.unregisterListeners(SurfServerEventListener)

        PaperPermissionRegistrar.disable()
    }

    override fun adminActions() = coreAdminActions()

    override fun adminSubtrees() = mapOf(name to adminActions(), "network" to networkAdminActions())
}
