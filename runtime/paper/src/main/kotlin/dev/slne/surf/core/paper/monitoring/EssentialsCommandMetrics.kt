package dev.slne.surf.core.paper.monitoring

import dev.jorel.commandapi.CommandAPI
import dev.slne.surf.core.core.common.monitoring.FeatureMetrics
import java.util.*
import java.util.concurrent.ConcurrentHashMap

/**
 * Counts the use of essentials' commands (`surf_core_essentials_commands_total{command}`). The
 * commands are learned while essentials registers them ([track]), so the feature code needs one
 * line and no list of names to keep up to date; [PaperMonitoringFeature] counts each player
 * command whose name is one of them.
 */
object EssentialsCommandMetrics {
    /** Command name or alias → the command's name. */
    private val commands = ConcurrentHashMap<String, String>()

    /** Runs [register] and remembers every CommandAPI command it registered as an essentials command. */
    inline fun track(register: () -> Unit) {
        val before = registered()
        register()
        remember(registered() - before.keys)
    }

    @PublishedApi
    internal fun registered(): Map<String, String> = runCatching {
        CommandAPI.getRegisteredCommands().flatMap { command ->
            (listOf(command.commandName()) + command.aliases()).map { it.lowercase(Locale.ROOT) to command.commandName() }
        }.toMap()
    }.getOrDefault(emptyMap())

    @PublishedApi
    internal fun remember(registered: Map<String, String>) {
        commands.putAll(registered)
    }

    /** A player ran [commandLine] (`/name args…`); counted if it is an essentials command. */
    fun commandRan(commandLine: String) {
        val label = commandLine.removePrefix("/").substringBefore(' ').substringAfter(':').lowercase(Locale.ROOT)
        val command = commands[label] ?: return
        FeatureMetrics.essentialsCommand(command)
    }
}
