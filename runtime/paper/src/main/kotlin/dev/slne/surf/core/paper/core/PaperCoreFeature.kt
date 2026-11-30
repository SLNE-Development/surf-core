package dev.slne.surf.core.paper.core

import com.github.shynixn.mccoroutine.folia.scope
import dev.slne.surf.api.core.luckperms.LuckPermsAccess
import dev.slne.surf.api.paper.event.register
import dev.slne.surf.api.paper.util.getPrefixedName
import dev.slne.surf.core.api.event.SurfServerOnlineEvent
import dev.slne.surf.core.api.event.SurfServerStoppingEvent
import dev.slne.surf.core.api.player.cache.OfflinePlayerNameCache
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.api.server.state.SurfServerState
import dev.slne.surf.core.core.client.ClientCoreInstance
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
import dev.slne.surf.core.paper.network.networkServerMaxPlayersCommand
import dev.slne.surf.core.paper.network.networkTeleportCommand
import dev.slne.surf.core.paper.player.PlayerConnectListener
import dev.slne.surf.core.paper.plugin
import dev.slne.surf.core.paper.server.surfServerInformationSyncTask
import net.luckperms.api.event.user.UserDataRecalculateEvent
import org.bukkit.Bukkit

/**
 * The former surf-core Paper plugin: server registry, player sessions, network commands (`/hub`,
 * `/whereami`, `/lastseen`, `/n…`), transfers. Its bootstrap phase runs in [PaperCoreBootstrap];
 * it is the first feature, so every other feature finds surf-core initialised.
 *
 * Its `config.yml` (server name, display name, category) stays in the root of the plugin folder.
 */
object PaperCoreFeature : PaperFeature {
    override val name = "core"
    override val switchable = false

    override suspend fun onLoad() {
        SurfEventBus.registerListener(SurfServerEventListener)
    }

    override suspend fun onEnable() {
        PaperPermissionRegistrar.enable()
        ClientCoreInstance.clientLoader.onEnable()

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
        networkServerMaxPlayersCommand()
        hubCommand()

        PlayerConnectListener.register()

        SurfServerService.addServer(
            SurfServer.current().copy(maxPlayers = Bukkit.getMaxPlayers())
        )

        luckPerms()

        surfServerInformationSyncTask.start()
        OfflinePlayerNameCache.startPulling(plugin.scope)
    }

    override suspend fun onDisable() {
        surfServerInformationSyncTask.stop()
        SurfEventBus.fire(SurfServerStoppingEvent(surfServerConfig.serverName))
        SurfServerService.changeState(SurfServer.current(), SurfServerState.STOPPING)
        SurfServerService.removeServer(SurfServer.current())

        ClientCoreInstance.clientLoader.onDisable()
        PaperPermissionRegistrar.disable()
    }

    override fun adminActions() = coreAdminActions()

    private fun luckPerms() {
        LuckPermsAccess.luckperms.eventBus.subscribe(
            plugin,
            UserDataRecalculateEvent::class.java
        ) { event ->
            val player = Bukkit.getPlayer(event.user.uniqueId) ?: return@subscribe
            player.scheduler.run(plugin, {
                player.displayName(player.getPrefixedName())
            }, null)
        }
    }
}
