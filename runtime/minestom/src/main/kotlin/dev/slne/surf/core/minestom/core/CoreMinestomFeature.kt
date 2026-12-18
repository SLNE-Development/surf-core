package dev.slne.surf.core.minestom.core

import dev.slne.surf.api.minestom.player.PlayerLimit
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.api.server.state.SurfServerState
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.server.ServerLifecycle
import dev.slne.surf.core.core.client.permission.LuckPermsPermissionRegistrar
import dev.slne.surf.api.core.event.SurfEventBus
import dev.slne.surf.core.core.common.server.SurfServerService
import dev.slne.surf.core.core.common.server.config.SurfServerConfiguration
import dev.slne.surf.core.minestom.MinestomFeature
import dev.slne.surf.core.minestom.SurfCoreMinestomPlugin
import dev.slne.surf.core.minestom.command.registerAdminShortcuts
import dev.slne.surf.core.minestom.event.MinestomSurfServerEventListener
import dev.slne.surf.core.minestom.hub.hubCommand
import dev.slne.surf.core.minestom.hub.whereAmICommand
import dev.slne.surf.core.minestom.network.networkAdminActions
import dev.slne.surf.core.minestom.player.MinestomPlayerConnectListener
import dev.slne.surf.core.minestom.server.MinestomRedisListener
import dev.slne.surf.core.minestom.transfer.MinestomTeleportRedisListener
import java.time.OffsetDateTime
import dev.slne.surf.core.core.common.server.SurfServerData

/**
 * The former surf-core Minestom plugin: server registry, player sessions, `/hub`, `/whereami`,
 * `/surfcore network …` and transfers. It is the first feature of [SurfCoreMinestomPlugin], so every other feature finds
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

        SurfEventBus.registerListeners(MinestomSurfServerEventListener)
        SurfCoreClient.redisApi.subscribeToEvents(MinestomTeleportRedisListener)
        SurfCoreClient.redisApi.subscribeToEvents(MinestomRedisListener)
    }

    /**
     * Registers this server in the network as starting. Called by the plugin right after Redis is
     * connected, still while loading (other plugins may rely on this server existing); it becomes
     * running in [markRunning], after the last feature is enabled.
     */
    fun registerServer() {
        val server = SurfServerData(
            name = surfServerConfig.serverName,
            displayName = surfServerConfig.serverDisplayName,
            category = surfServerConfig.serverCategory,
            state = SurfServerState.STARTING,
            maxPlayers = PlayerLimit.maxPlayers ?: 0,
            uuid = surfServerConfig.serverUuid,
            startedAt = OffsetDateTime.now(),
        )

        ServerLifecycle.registerStarting(server)
    }

    /** Sets this server to `RUNNING` and announces it; called after the last feature is enabled. */
    fun markRunning() {
        val server = SurfServerService.ownServer
            ?: error("Server ${surfServerConfig.serverName} is not registered")
        ServerLifecycle.markRunning(server, onlineAnnouncedByLauncher = ServerLifecycle.launcherAnnouncesOnline)
    }

    override suspend fun onEnable() {
        // Minestom has no permission registry of its own; surf-api's LuckPerms integration learns
        // the nodes by checking them, as on Velocity.
        permissionRegistration = LuckPermsPermissionRegistrar.attach()

        hubCommand()
        whereAmICommand()
        // the former /nlist, /ninfo, … as shortcuts of /surfcore network
        registerAdminShortcuts(adminSubtrees())

        MinestomPlayerConnectListener.register(SurfCoreMinestomPlugin.eventNode)
    }

    override suspend fun onDisable() {
        val server = SurfServerService.ownServer

        if (server != null) ServerLifecycle.unregister(server)
        SurfEventBus.unregisterListeners(MinestomSurfServerEventListener)

        permissionRegistration?.close()
        permissionRegistration = null
    }

    override fun adminActions() = coreAdminActions()

    override fun adminSubtrees() = mapOf(id to adminActions(), "network" to networkAdminActions())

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
