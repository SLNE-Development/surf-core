package dev.slne.surf.core.paper.error

import com.github.shynixn.mccoroutine.folia.MCCoroutineExceptionEvent
import dev.slne.surf.core.core.common.monitoring.CoreMonitoring
import dev.slne.surf.monitoring.error.Capture
import dev.slne.surf.monitoring.error.ErrorDetails
import dev.slne.surf.core.core.client.error.ErrorMessages
import dev.slne.surf.monitoring.error.ErrorPlatformHooks
import dev.slne.surf.monitoring.error.ErrorPlayer
import dev.slne.surf.monitoring.error.LoadedPlugin
import dev.slne.surf.monitoring.error.PluginOwnerLookup
import dev.slne.surf.monitoring.error.RunningCommand
import dev.slne.surf.monitoring.error.SurfErrorReporter
import dev.slne.surf.core.paper.core.surfServerConfig
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.bukkit.event.server.PluginDisableEvent
import org.bukkit.event.server.PluginEnableEvent
import org.bukkit.plugin.Plugin

/**
 * Error reporting on Paper (docs/error-reporting.md). Installed in the bootstrap phase, before
 * any other plugin loads, so the Log4j2 appender and the uncaught handler see everything from
 * then on.
 */
object PaperErrorReporting {
    const val PLUGIN_NAME = "surf-core-paper"

    private val owners = PluginOwnerLookup {
        val server = Bukkit.getServer() ?: return@PluginOwnerLookup emptyList()
        server.pluginManager.plugins.map { LoadedPlugin(it.name, it.javaClass.classLoader) }
    }

    fun install(dataDirectory: Path) {
        ErrorPlatformHooks.current = PaperErrorHooks
        SurfErrorReporter.install(
            CoreMonitoring.errorSetup(
                platform = "paper",
                ownPlugin = PLUGIN_NAME,
                dataDirectory = dataDirectory,
                server = { runCatching { surfServerConfig.serverName }.getOrNull() },
                serverCategory = { runCatching { surfServerConfig.serverCategory }.getOrNull() },
                ownerOf = owners,
                pluginNames = owners::pluginNames,
            )
        )
    }

    /** Registers the listeners once the plugin is enabled (Bukkit's event system exists then). */
    fun enable(plugin: Plugin) {
        Bukkit.getPluginManager().registerEvents(PaperErrorListener, plugin)
    }

    fun shutdown() {
        SurfErrorReporter.shutdown()
        // Last, so the log lines of the shutdown are still shipped.
        CoreMonitoring.shutdown()
    }

    private object PaperErrorListener : Listener {
        /** The command each thread is about to run, see [PaperErrorHooks.runningCommand]. */
        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        fun onCommand(event: PlayerCommandPreprocessEvent) {
            PaperErrorHooks.commandStarting(event.player, event.message)
        }

        /**
         * A coroutine of any plugin's mccoroutine scope failed. Reported here with the plugin
         * mccoroutine names; mccoroutine logs it afterwards, which the appender recognises.
         */
        @EventHandler(priority = EventPriority.MONITOR)
        fun onCoroutineException(event: MCCoroutineExceptionEvent) {
            SurfErrorReporter.report(event.exception, Capture.COROUTINE, ErrorDetails(plugin = event.plugin.name))
        }

        @EventHandler
        fun onPluginEnable(event: PluginEnableEvent) = owners.invalidate()

        @EventHandler
        fun onPluginDisable(event: PluginDisableEvent) = owners.invalidate()
    }
}

/**
 * Paper's part of log captures: Bukkit players in log parameters, the sender of a command whose
 * failure Paper logs as "Command exception: /…" without naming the sender, and the code message.
 */
internal object PaperErrorHooks : ErrorPlatformHooks {
    private class Started(val command: RunningCommand, val at: Long)

    /** Thread name → the command a player started on it last. Paper runs it right afterwards. */
    private val started = ConcurrentHashMap<String, Started>()

    /** How long after its start a failing command is still matched to its sender. */
    private const val MATCH_WINDOW_MILLIS = 2_000L

    fun commandStarting(player: Player, message: String) {
        if (started.size > 1_000) started.clear()
        started[Thread.currentThread().name] = Started(
            RunningCommand(ErrorPlayer(player.uniqueId, player.name), message.take(200)),
            System.currentTimeMillis(),
        )
    }

    override fun playerOf(value: Any?): ErrorPlayer? =
        (value as? Player)?.let { ErrorPlayer(it.uniqueId, it.name) }

    override fun runningCommand(thread: String, timeMillis: Long): RunningCommand? {
        val entry = started[thread] ?: return null
        val age = timeMillis - entry.at
        return entry.command.takeIf { age in 0..MATCH_WINDOW_MILLIS }
    }

    override fun tellCommandFailure(player: ErrorPlayer, code: String) {
        Bukkit.getPlayer(player.uuid)?.sendMessage(ErrorMessages.internalError(player.uuid, code))
    }
}
