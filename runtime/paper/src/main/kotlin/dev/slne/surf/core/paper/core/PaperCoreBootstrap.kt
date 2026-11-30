package dev.slne.surf.core.paper.core

import dev.slne.surf.core.api.event.SurfServerStartEvent
import dev.slne.surf.core.api.paper.CorePlayerInfoProvider
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.api.server.state.SurfServerState
import dev.slne.surf.core.core.common.event.SurfEventBus
import dev.slne.surf.core.core.common.server.SurfServerService
import dev.slne.surf.core.core.common.server.config.SurfServerConfiguration
import dev.slne.surf.core.launcher.api.LauncherConstants
import dev.slne.surf.core.paper.player.DefaultCorePlayerInfoProvider
import io.papermc.paper.plugin.bootstrap.BootstrapContext
import java.time.OffsetDateTime

/**
 * The bootstrap phase of the core feature (formerly surf-core-paper's `PaperBootstrap`), run by
 * [dev.slne.surf.core.paper.SurfCorePaperBootstrap] before any other feature loads: reads
 * `config.yml` from the root of the plugin folder and sets the [CorePlayerInfoProvider]. It opens
 * no connections; [registerServer] announces this server once Redis is connected (end of the
 * plugin's load phase).
 */
@Suppress("UnstableApiUsage")
object PaperCoreBootstrap {
    lateinit var context: BootstrapContext
        private set
    lateinit var surfServerConfiguration: SurfServerConfiguration
        private set

    fun bootstrap(context: BootstrapContext) {
        this.context = context

        surfServerConfiguration = SurfServerConfiguration(context.dataDirectory)

        if (surfServerConfig.serverName.isUnknown() || surfServerConfig.serverDisplayName.isUnknown() || surfServerConfig.serverCategory.isUnknown()) {
            error("Failed to load server config, please check your config file and make sure all fields are filled correctly!")
        }

        CorePlayerInfoProvider.setInstance(DefaultCorePlayerInfoProvider)
    }

    /**
     * Registers this server as [SurfServerState.STARTING] in the network's server registry. Called
     * right after Redis connected, so plugins loading after surf-core find this server.
     */
    fun registerServer() {
        val server = SurfServer(
            name = surfServerConfig.serverName,
            displayName = surfServerConfig.serverDisplayName,
            category = surfServerConfig.serverCategory,
            state = SurfServerState.STARTING,
            maxPlayers = 0,
            uuid = surfServerConfig.serverUuid,
            startedAt = OffsetDateTime.now()
        )

        if (System.getProperty(LauncherConstants.PROPERTY_LAUNCHED_BY_CORE) == null) {
            SurfEventBus.fire(SurfServerStartEvent(surfServerConfig.serverName))
        }

        SurfServerService.addServer(server)
    }
}

fun String.isUnknown() =
    this.equals("unknown", ignoreCase = true) || this.isBlank() || this.isEmpty()

val surfServerConfig get() = PaperCoreBootstrap.surfServerConfiguration.config

/**
 * Whether this server runs without a proxy (`standalone: true` in `config.yml`): it then creates
 * and closes the players' network sessions itself, see
 * [dev.slne.surf.core.paper.player.PlayerConnectListener].
 */
val isStandaloneServer: Boolean get() = surfServerConfig.standalone
