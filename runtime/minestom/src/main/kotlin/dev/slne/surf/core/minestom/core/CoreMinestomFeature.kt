package dev.slne.surf.core.minestom.core

import dev.slne.surf.api.minestom.player.PlayerLimit
import dev.slne.surf.core.api.event.SurfServerOnlineEvent
import dev.slne.surf.core.api.event.SurfServerStartEvent
import dev.slne.surf.core.api.event.SurfServerStoppingEvent
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.api.server.state.SurfServerState
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.permission.LuckPermsPermissionRegistrar
import dev.slne.surf.core.core.common.event.SurfEventBus
import dev.slne.surf.core.core.common.server.SurfServerService
import dev.slne.surf.core.core.common.server.config.SurfServerConfiguration
import dev.slne.surf.core.minestom.MinestomFeature
import dev.slne.surf.core.minestom.SurfCoreMinestomPlugin
import dev.slne.surf.core.minestom.event.MinestomSurfServerEventListener
import dev.slne.surf.core.minestom.hub.hubCommand
import dev.slne.surf.core.minestom.hub.whereAmICommand
import dev.slne.surf.core.minestom.network.lastSeenCommand
import dev.slne.surf.core.minestom.network.networkBroadcastCommand
import dev.slne.surf.core.minestom.network.networkInformationCommand
import dev.slne.surf.core.minestom.network.networkListCommand
import dev.slne.surf.core.minestom.network.networkSendCommand
import dev.slne.surf.core.minestom.network.networkServerCommand
import dev.slne.surf.core.minestom.network.networkServerMaxPlayersCommand
import dev.slne.surf.core.minestom.network.networkTeleportCommand
import dev.slne.surf.core.minestom.player.MinestomPlayerConnectListener
import dev.slne.surf.core.minestom.server.MinestomRedisListener
import dev.slne.surf.core.minestom.transfer.MinestomTeleportRedisListener
import java.time.OffsetDateTime

/**
 * The former surf-core Minestom plugin: server registry, player sessions, network commands and
 * transfers. It is the first feature of [SurfCoreMinestomPlugin], so every other feature finds
 * surf-core initialised: [onLoad] registers its Redis listeners on the shared connection, and the
 * plugin calls [registerServer] right after connecting Redis, still while loading.
 *
 * Its `config.yml` (server name, display name, category) stays in the root of the plugin folder.
 */
object CoreMinestomFeature : MinestomFeature {
    override val id = "core"
    override val switchable = false

    val surfServerConfiguration by lazy { SurfServerConfiguration(SurfCoreMinestomPlugin.dataDirectory) }

    private var permissionRegistration: AutoCloseable? = null

    override suspend fun onLoad() {
        validateConfig()

        SurfEventBus.registerListener(MinestomSurfServerEventListener)
        SurfCoreClient.redisApi.subscribeToEvents(MinestomTeleportRedisListener)
        SurfCoreClient.redisApi.subscribeToEvents(MinestomRedisListener)
    }

    /**
     * Registers this server in the network (starting, then running). Called by the plugin right
     * after Redis is connected, before any feature is enabled.
     */
    suspend fun registerServer() {
        val server = SurfServer(
            name = surfServerConfig.serverName,
            displayName = surfServerConfig.serverDisplayName,
            category = surfServerConfig.serverCategory,
            state = SurfServerState.STARTING,
            maxPlayers = PlayerLimit.maxPlayers ?: 0,
            uuid = surfServerConfig.serverUuid,
            startedAt = OffsetDateTime.now(),
        )

        SurfEventBus.fire(SurfServerStartEvent(server.name))
        SurfServerService.addServer(server)

        SurfEventBus.fire(SurfServerOnlineEvent(server.name))
        SurfServerService.changeState(server, SurfServerState.RUNNING)
    }

    override suspend fun onEnable() {
        // Minestom has no permission registry of its own; surf-api's LuckPerms integration learns
        // the nodes by checking them, as on Velocity.
        permissionRegistration = LuckPermsPermissionRegistrar.attach()

        hubCommand()
        lastSeenCommand()
        networkBroadcastCommand()
        networkInformationCommand()
        networkListCommand()
        networkSendCommand()
        networkServerCommand()
        networkServerMaxPlayersCommand()
        networkTeleportCommand()
        whereAmICommand()

        MinestomPlayerConnectListener.register(SurfCoreMinestomPlugin.eventNode)
    }

    override suspend fun onDisable() {
        val server = SurfServerService.getServerByName(surfServerConfig.serverName)

        if (server != null) {
            SurfEventBus.fire(SurfServerStoppingEvent(server.name))
            SurfServerService.changeState(server, SurfServerState.STOPPING)
            SurfServerService.removeServer(server)
        }

        permissionRegistration?.close()
        permissionRegistration = null
    }

    override fun adminActions() = coreAdminActions()

    private fun validateConfig() {
        require(!surfServerConfig.serverName.isUnknown()) {
            "The Minestom surf-core server name must be configured"
        }
        require(!surfServerConfig.serverDisplayName.isUnknown()) {
            "The Minestom surf-core server display name must be configured"
        }
        require(!surfServerConfig.serverCategory.isUnknown()) {
            "The Minestom surf-core server category must be configured"
        }
    }
}

private fun String.isUnknown() = isBlank() || equals("unknown", ignoreCase = true)

val surfServerConfig get() = CoreMinestomFeature.surfServerConfiguration.config
