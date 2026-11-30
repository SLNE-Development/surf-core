package dev.slne.surf.core.velocity.core

import com.github.shynixn.mccoroutine.velocity.registerSuspend
import com.github.shynixn.mccoroutine.velocity.scope
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.event.SurfServerOnlineEvent
import dev.slne.surf.core.api.event.SurfServerStartEvent
import dev.slne.surf.core.api.event.SurfServerStoppingEvent
import dev.slne.surf.core.api.player.cache.OfflinePlayerNameCache
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.api.server.state.SurfServerState
import dev.slne.surf.core.api.util.sendText
import dev.slne.surf.core.core.client.ClientCoreInstance
import dev.slne.surf.core.core.client.permission.LuckPermsPermissionRegistrar
import dev.slne.surf.core.core.common.event.SurfEventBus
import dev.slne.surf.core.core.common.server.SurfServerService
import dev.slne.surf.core.core.common.server.config.SurfServerConfiguration
import dev.slne.surf.core.core.common.util.appendCorePrefix
import dev.slne.surf.core.core.common.util.niceRed
import dev.slne.surf.core.launcher.api.LauncherConstants
import dev.slne.surf.core.velocity.VelocityFeature
import dev.slne.surf.core.velocity.core.config.VelocityCoreConfigManager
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
import kotlinx.coroutines.runBlocking
import net.kyori.adventure.text.format.TextDecoration

/**
 * The former surf-core Velocity plugin: proxy registration, player sessions and authentication,
 * transfers and the `/core` command. It is the first feature of
 * [dev.slne.surf.core.velocity.SurfCoreVelocityPlugin]: [bootstrap] runs in the plugin's
 * constructor, as surf-core did, so the proxy is registered before any other plugin initialises.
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
     * Connects surf-core's RabbitMQ and Redis (listeners and request handlers are registered
     * before Redis connects) and registers this proxy as starting.
     */
    fun bootstrap() {
        surfServerConfiguration = SurfServerConfiguration(plugin.dataPath)

        runBlocking {
            ClientCoreInstance.clientLoader.onBootstrap()
            ClientCoreInstance.clientLoader.onLoad()
        }

        AuthenticationService.init()

        ClientCoreInstance.clientLoader.withListener(VelocityRedisListener)
        ClientCoreInstance.clientLoader.withRequestResponseHandler(SendPlayerToProxyHandler)
        ClientCoreInstance.clientLoader.withRequestResponseHandler(SendPlayerToServerHandler)
        ClientCoreInstance.clientLoader.connectRedis()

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

    /**
     * Registers the login domains in the config store (started after [bootstrap]); nothing reads
     * them before the [AuthenticationListener] is registered in [onEnable].
     */
    override suspend fun onLoad() {
        velocityCoreConfigManager.registerSettings()
    }

    override suspend fun onEnable() {
        // Velocity has no permission registration API: LuckPerms learns the nodes by checking them.
        permissionRegistration = LuckPermsPermissionRegistrar.attach()
        ClientCoreInstance.clientLoader.onEnable()

        SurfEventBus.fire(SurfServerOnlineEvent(surfServerConfig.serverName))
        plugin.eventManager.register(plugin, AuthenticationListener)
        plugin.eventManager.register(plugin, VelocityServerListener)
        plugin.eventManager.registerSuspend(plugin, ConnectionListener)

        SurfServerService.changeState(SurfProxyServer.current(), SurfServerState.RUNNING)

        coreCommand()

        surfPlayerSyncTask.start()
        OfflinePlayerNameCache.startPulling(plugin.container.scope)
    }

    override suspend fun onDisable() {
        surfPlayerSyncTask.stop()

        SurfEventBus.fire(SurfServerStoppingEvent(surfServerConfig.serverName))

        SurfCoreApi.getOnlinePlayers().forEach {
            it.sendText {
                appendCorePrefix()
                niceRed("SYSTEM-NEUSTART", TextDecoration.BOLD)
                spacer(": ")
                spacer("Derzeit werden Hintergrundsysteme neugestartet. Bitte habt Verständnis, sollten in diesem Zeitraum Probleme auftreten!")
            }
        }

        SurfServerService.changeState(SurfProxyServer.current(), SurfServerState.STOPPING)
        SurfServerService.removeServer(SurfProxyServer.current())

        plugin.proxy.allPlayers.forEach {
            it.disconnect(buildText {
                appendKickDisconnectMessage(
                    {
                        variableValue("Der Proxy wird heruntergefahren...")
                    }, {
                        spacer("Bitte verbinde dich später erneut.")
                    }
                )
            })
        }

        ClientCoreInstance.clientLoader.onDisable()
        permissionRegistration?.close()
        permissionRegistration = null
    }
}

val velocityCoreConfigManager by lazy { VelocityCoreConfigManager() }

/** The login domains (feature `core` in the config store), as currently effective. */
val velocityCoreSettings get() = velocityCoreConfigManager.settings.value

val proxy get() = plugin.proxy
val surfServerConfig get() = CoreVelocityFeature.surfServerConfiguration.config
