package dev.slne.surf.core.velocity.error

import com.github.shynixn.mccoroutine.velocity.MCCoroutineExceptionEvent
import com.velocitypowered.api.event.PostOrder
import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.proxy.Player
import com.velocitypowered.api.proxy.ProxyServer
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.core.common.monitoring.CoreMonitoring
import dev.slne.surf.monitoring.error.Capture
import dev.slne.surf.monitoring.error.ErrorDetails
import dev.slne.surf.core.core.client.error.ErrorMessages
import dev.slne.surf.monitoring.error.ErrorPlatformHooks
import dev.slne.surf.monitoring.error.ErrorPlayer
import dev.slne.surf.monitoring.error.LoadedPlugin
import dev.slne.surf.monitoring.error.PluginOwnerLookup
import dev.slne.surf.monitoring.error.SurfErrorReporter
import java.nio.file.Path
import kotlin.jvm.optionals.getOrNull
import dev.slne.surf.core.api.SurfCoreApi

/**
 * Error reporting on Velocity (docs/error-reporting.md). Installed while surf-core's plugin is
 * constructed, so everything from then on is captured.
 */
object VelocityErrorReporting {
    const val PLUGIN_ID = "surf-core-velocity"

    fun install(proxy: ProxyServer, dataDirectory: Path) {
        val owners = PluginOwnerLookup {
            proxy.pluginManager.plugins.mapNotNull { container ->
                val instance = container.instance.getOrNull() ?: return@mapNotNull null
                LoadedPlugin(container.description.id, instance.javaClass.classLoader)
            }
        }
        ErrorPlatformHooks.current = VelocityErrorHooks(proxy)
        SurfErrorReporter.install(
            CoreMonitoring.errorSetup(
                platform = "velocity",
                ownPlugin = PLUGIN_ID,
                dataDirectory = dataDirectory,
                server = { runCatching { SurfCoreApi.currentCommonServer().name }.getOrNull() },
                serverCategory = { runCatching { SurfCoreApi.currentCommonServer().category }.getOrNull() },
                ownerOf = owners,
                pluginNames = owners::pluginNames,
            )
        )
    }

    fun shutdown() {
        SurfErrorReporter.shutdown()
        // Last, so the log lines of the shutdown are still shipped.
        CoreMonitoring.shutdown()
    }

    /** Registered with the event manager once the plugin is constructed. */
    object Listener {
        /** A coroutine of any plugin's mccoroutine scope failed. */
        @Subscribe(order = PostOrder.LAST)
        fun onCoroutineException(event: MCCoroutineExceptionEvent) {
            SurfErrorReporter.report(
                event.exception,
                Capture.COROUTINE,
                ErrorDetails(plugin = event.plugin.description.id),
            )
        }
    }
}

private class VelocityErrorHooks(private val proxy: ProxyServer) : ErrorPlatformHooks {
    override fun playerOf(value: Any?): ErrorPlayer? =
        (value as? Player)?.let { ErrorPlayer(it.uniqueId, it.username) }

    override fun tellCommandFailure(player: ErrorPlayer, code: String) {
        proxy.getPlayer(player.uuid).getOrNull()?.sendMessage(ErrorMessages.internalError(player.uuid, code))
    }
}
