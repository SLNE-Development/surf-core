package dev.slne.surf.core.minestom.error

import dev.slne.surf.api.minestom.plugin.PluginManager
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.core.common.monitoring.CoreMonitoring
import dev.slne.surf.monitoring.error.Capture
import dev.slne.surf.core.core.client.error.ErrorMessages
import dev.slne.surf.monitoring.error.ErrorPlatformHooks
import dev.slne.surf.monitoring.error.ErrorPlayer
import dev.slne.surf.monitoring.error.LoadedPlugin
import dev.slne.surf.monitoring.error.PluginOwnerLookup
import dev.slne.surf.monitoring.error.SurfErrorReporter
import java.nio.file.Path
import net.minestom.server.MinecraftServer
import net.minestom.server.entity.Player
import net.minestom.server.exception.ExceptionHandler
import dev.slne.surf.core.api.SurfCoreApi

/**
 * Error reporting on Minestom (docs/error-reporting.md). Besides the Log4j2 appender (surf-api's
 * Minestom console logs through Log4j2), Minestom's own `ExceptionManager` is chained: event
 * listeners, scheduler tasks and packet handlers of every plugin end up there.
 */
object MinestomErrorReporting {
    const val PLUGIN_ID = "surf-core-minestom"

    private var previousHandler: ExceptionHandler? = null
    private var ourHandler: ExceptionHandler? = null

    fun install(dataDirectory: Path) {
        val owners = PluginOwnerLookup {
            runCatching { PluginManager.instance.plugins }.getOrDefault(emptyList())
                .map { LoadedPlugin(it.meta.id, it.javaClass.classLoader) }
        }
        ErrorPlatformHooks.current = MinestomErrorHooks
        SurfErrorReporter.install(
            CoreMonitoring.errorSetup(
                platform = "minestom",
                ownPlugin = PLUGIN_ID,
                dataDirectory = dataDirectory,
                server = { runCatching { SurfCoreApi.currentCommonServer().name }.getOrNull() },
                serverCategory = { runCatching { SurfCoreApi.currentCommonServer().category }.getOrNull() },
                ownerOf = owners,
                pluginNames = owners::pluginNames,
            )
        )
        chainExceptionManager()
    }

    private fun chainExceptionManager() {
        val manager = runCatching { MinecraftServer.getExceptionManager() }.getOrNull() ?: return
        val previous = manager.exceptionHandler
        val handler = ExceptionHandler { throwable ->
            runCatching { SurfErrorReporter.report(throwable, Capture.SERVER) }
            previous?.handleException(throwable)
        }
        previousHandler = previous
        ourHandler = handler
        manager.setExceptionHandler(handler)
    }

    fun shutdown() {
        val manager = runCatching { MinecraftServer.getExceptionManager() }.getOrNull()
        if (manager != null && manager.exceptionHandler === ourHandler) {
            manager.setExceptionHandler(previousHandler)
        }
        ourHandler = null
        previousHandler = null
        SurfErrorReporter.shutdown()
        // Last, so the log lines of the shutdown are still shipped.
        CoreMonitoring.shutdown()
    }
}

private object MinestomErrorHooks : ErrorPlatformHooks {
    override fun playerOf(value: Any?): ErrorPlayer? =
        (value as? Player)?.let { ErrorPlayer(it.uuid, it.username) }

    override fun tellCommandFailure(player: ErrorPlayer, code: String) {
        MinecraftServer.getConnectionManager().getOnlinePlayerByUuid(player.uuid)
            ?.sendMessage(ErrorMessages.internalError(player.uuid, code))
    }
}
