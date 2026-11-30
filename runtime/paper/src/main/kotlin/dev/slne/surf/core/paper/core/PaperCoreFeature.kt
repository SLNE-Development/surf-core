package dev.slne.surf.core.paper.core

import com.github.shynixn.mccoroutine.folia.scope
import dev.slne.surf.api.paper.event.register
import dev.slne.surf.core.api.event.SurfServerOnlineEvent
import dev.slne.surf.core.api.event.SurfServerStoppingEvent
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.api.server.state.SurfServerState
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.common.event.SurfEventBus
import dev.slne.surf.core.core.common.server.SurfServerService
import dev.slne.surf.core.launcher.api.LauncherConstants
import dev.slne.surf.core.paper.PaperFeature
import dev.slne.surf.core.paper.event.SurfServerEventListener
import dev.slne.surf.core.paper.hub.hubCommand
import dev.slne.surf.core.paper.hub.whereAmICommand
import dev.slne.surf.core.paper.network.lastSeenCommand
import dev.slne.surf.core.paper.network.networkBroadcastCommand
import dev.slne.surf.core.paper.network.networkInformationCommand
import dev.slne.surf.core.paper.network.networkListCommand
import dev.slne.surf.core.paper.network.networkSendCommand
import dev.slne.surf.core.paper.network.networkServerCommand
import dev.slne.surf.core.paper.network.networkTeleportCommand
import dev.slne.surf.core.paper.player.PlayerConnectListener
import dev.slne.surf.core.paper.plugin
import dev.slne.surf.core.paper.server.PaperRedisListener
import dev.slne.surf.core.paper.server.surfServerInformationSyncTask
import dev.slne.surf.core.paper.transfer.TeleportRedisListener
import org.bukkit.Bukkit

/**
 * The former surf-core Paper plugin: server registry, player sessions, network commands (`/hub`,
 * `/whereami`, `/lastseen`, `/n…`), transfers. Its bootstrap phase runs in [PaperCoreBootstrap];
 * it is the first feature, so every other feature finds surf-core initialised.
 *
 * Its `config.yml` (server name, display name, category, standalone) stays in the root of the
 * plugin folder.
 */
object PaperCoreFeature : PaperFeature {
    override val name = "core"
    override val switchable = false

    override suspend fun onLoad() {
        SurfEventBus.registerListener(SurfServerEventListener)

        val redis = SurfCoreClient.redisApi
        redis.subscribeToEvents(TeleportRedisListener)
        redis.subscribeToEvents(PaperRedisListener)
    }

    override suspend fun onEnable() {
        PaperPermissionRegistrar.enable()

        SurfServerService.changeState(SurfServer.current(), SurfServerState.RUNNING)

        if (System.getProperty(LauncherConstants.PROPERTY_LAUNCHED_BY_CORE) == null) {
            SurfEventBus.fire(SurfServerOnlineEvent(surfServerConfig.serverName))
        }

        lastSeenCommand()
        networkListCommand()
        networkTeleportCommand()
        whereAmICommand()
        networkInformationCommand()
        networkServerCommand()
        networkBroadcastCommand()
        networkSendCommand()
        hubCommand()

        PlayerConnectListener.register()

        SurfServerService.addServer(
            SurfServer.current().copy(maxPlayers = Bukkit.getMaxPlayers())
        )

        surfServerInformationSyncTask.start()
        SurfCoreClient.start(plugin.scope)
    }

    override suspend fun onDisable() {
        surfServerInformationSyncTask.stop()
        SurfEventBus.fire(SurfServerStoppingEvent(surfServerConfig.serverName))
        SurfServerService.changeState(SurfServer.current(), SurfServerState.STOPPING)
        SurfServerService.removeServer(SurfServer.current())

        PaperPermissionRegistrar.disable()
    }

    override fun adminActions() = coreAdminActions()
}
