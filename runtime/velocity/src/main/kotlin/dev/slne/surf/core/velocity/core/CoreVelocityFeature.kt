package dev.slne.surf.core.velocity.core

import com.github.shynixn.mccoroutine.velocity.registerSuspend
import com.velocitypowered.api.proxy.Player
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.event.SurfServerOnlineEvent
import dev.slne.surf.core.api.event.SurfServerStartEvent
import dev.slne.surf.core.api.event.SurfServerStoppingEvent
import dev.slne.surf.core.api.player.sendText
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.api.server.state.SurfServerState
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.permission.LuckPermsPermissionRegistrar
import dev.slne.surf.core.core.common.event.SurfEventBus
import dev.slne.surf.core.core.common.server.SurfServerService
import dev.slne.surf.core.core.common.server.config.SurfServerConfiguration
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.launcher.api.LauncherConstants
import dev.slne.surf.core.velocity.VelocityFeature
import dev.slne.surf.core.velocity.core.config.VelocityCoreConfigManager
import dev.slne.surf.core.velocity.friends.NetworkConnectionPublisher
import dev.slne.surf.core.velocity.player.ConnectionListener
import dev.slne.surf.core.velocity.player.auth.AuthenticationListener
import dev.slne.surf.core.velocity.player.auth.AuthenticationService
import dev.slne.surf.core.velocity.player.surfPlayerSyncTask
import dev.slne.surf.core.velocity.plugin
import dev.slne.surf.core.velocity.server.VelocityRedisListener
import dev.slne.surf.core.velocity.server.VelocityServerListener
import dev.slne.surf.core.velocity.transfer.SendPlayerToProxyHandler
import dev.slne.surf.core.velocity.transfer.SendPlayerToServerHandler
import java.net.InetSocketAddress
import java.time.OffsetDateTime

/**
 * The former surf-core Velocity plugin: proxy registration, player sessions and authentication,
 * transfers and `/surfcorevelocity core …` (formerly `/core`). It is the first feature of
 * [dev.slne.surf.core.velocity.SurfCoreVelocityPlugin], so it is loaded and enabled before every
 * other feature: [onLoad] registers its Redis listeners on the shared [SurfCoreClient] connection,
 * [onEnable] registers this proxy (once Redis is connected) before any other feature enables.
 *
 * Its `config.yml` and `velocity-config.yml` stay in the root of the plugin folder.
 */
object CoreVelocityFeature : VelocityFeature {
    override val id = "core"
    override val switchable = false

    lateinit var surfServerConfiguration: SurfServerConfiguration
        private set

    private var permissionRegistration: AutoCloseable? = null

    /**
     * Reads `config.yml` (this proxy's identity). Called from the plugin constructor: the config
     * store needs the name before any feature loads. Opens no connection.
     */
    fun loadServerConfiguration() {
        surfServerConfiguration = SurfServerConfiguration(plugin.dataPath)
    }

    override suspend fun onLoad() {
        // Login domains in the config store; nothing reads them before the AuthenticationListener
        // is registered in onEnable.
        velocityCoreConfigManager.registerSettings()

        AuthenticationService.init()

        val redisApi = SurfCoreClient.redisApi
        redisApi.subscribeToEvents(VelocityRedisListener)
        redisApi.registerRequestHandler(SendPlayerToProxyHandler)
        redisApi.registerRequestHandler(SendPlayerToServerHandler)
    }

    /** Reports the network join to every server (friends notices and greeting). */
    override suspend fun onNetworkJoin(player: Player, serverName: String) {
        NetworkConnectionPublisher.onNetworkJoin(player, serverName)
    }

    /** Reports the network quit to every server (friends notices, chat spies). */
    override suspend fun onNetworkQuit(player: Player) {
        NetworkConnectionPublisher.onNetworkQuit(player)
    }

    /**
     * Hands the enabled features (in registration order) to the core, which dispatches
     * [VelocityFeature.onNetworkJoin] and [VelocityFeature.onNetworkQuit] to them.
     */
    fun useFeatures(features: List<VelocityFeature>) {
        ConnectionListener.features = features.toList()
    }

    /** Registers this proxy as starting; needs a connected Redis. */
    private fun registerProxy() {
        val server = SurfProxyServer(
            name = surfServerConfig.serverName,
            displayName = surfServerConfig.serverDisplayName,
            category = surfServerConfig.serverCategory,
            state = SurfServerState.STARTING,
            maxPlayers = plugin.proxy.configuration.showMaxPlayers,
            uuid = surfServerConfig.serverUuid,
            startedAt = OffsetDateTime.now(),
            address = InetSocketAddress(
                velocityCoreConfigManager.config.connectionAddress.host,
                velocityCoreConfigManager.config.connectionAddress.port
            )
        )

        if (System.getProperty(LauncherConstants.PROPERTY_LAUNCHED_BY_CORE) == null) {
            SurfEventBus.fire(SurfServerStartEvent(surfServerConfig.serverName))
        }

        SurfServerService.addServer(server)
    }

    override suspend fun onEnable() {
        // Velocity has no permission registration API: LuckPerms learns the nodes by checking them.
        permissionRegistration = LuckPermsPermissionRegistrar.attach()
        registerProxy()

        SurfEventBus.fire(SurfServerOnlineEvent(surfServerConfig.serverName))
        plugin.eventManager.register(plugin, AuthenticationListener)
        plugin.eventManager.register(plugin, VelocityServerListener)
        plugin.eventManager.registerSuspend(plugin, ConnectionListener)

        SurfServerService.changeState(SurfProxyServer.current(), SurfServerState.RUNNING)


        surfPlayerSyncTask.start()
    }

    override suspend fun onDisable() {
        surfPlayerSyncTask.stop()

        SurfEventBus.fire(SurfServerStoppingEvent(surfServerConfig.serverName))

        SurfCoreApi.onlinePlayers().forEach {
            it.sendText(SurfTranslations.translate(it.uuid, "core.proxy.restart-notice"))
        }

        SurfServerService.changeState(SurfProxyServer.current(), SurfServerState.STOPPING)
        SurfServerService.removeServer(SurfProxyServer.current())

        plugin.proxy.allPlayers.forEach {
            val language = SurfTranslations.language(it.uniqueId)
            it.disconnect(buildText {
                appendKickDisconnectMessage(
                    {
                        append(SurfTranslations.translate(language, "core.proxy.stopping"))
                    }, {
                        append(SurfTranslations.translate(language, "core.proxy.reconnect-later"))
                    }
                )
            })
        }

        permissionRegistration?.close()
        permissionRegistration = null
    }

    override fun adminActions() = coreAdminActions()
}

val velocityCoreConfigManager by lazy { VelocityCoreConfigManager() }

/** The login domains (feature `core` in the config store), as currently effective. */
val velocityCoreSettings get() = velocityCoreConfigManager.settings.value

val proxy get() = plugin.proxy
val surfServerConfig get() = CoreVelocityFeature.surfServerConfiguration.config
