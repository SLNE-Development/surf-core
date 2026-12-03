package dev.slne.surf.core.launcher.server.config

import dev.slne.surf.api.core.config.SpongeYmlConfigClass
import kotlin.io.path.Path
import org.spongepowered.configurate.objectmapping.ConfigSerializable
import org.spongepowered.configurate.objectmapping.meta.Comment

/**
 * `core-launcher-config.yml` in the server's working directory. See `docs/launcher.md`.
 *
 * The server's identity (name, display name, category, UUID) is not configured here: the launcher
 * reads it from the surf-core plugin's `config.yml` (`plugins/surf-core-<platform>/config.yml`).
 */
@ConfigSerializable
data class CoreLauncherConfig(
    @param:Comment(
        "Command that starts the server, split into arguments like a shell does (quotes group words). " +
                "\${NAME} is replaced with the environment variable NAME, e.g. -Xmx\${SERVER_MEMORY}M. " +
                "Ignored when server-startup-arguments is set."
    )
    val serverStartupCommand: String = "java -jar server.jar --nogui",
    @param:Comment("The startup command as a list of single arguments; wins over server-startup-command when not empty.")
    val serverStartupArguments: List<String> = emptyList(),
    @param:Comment("Server platform: auto, paper, velocity or minestom. auto looks at the plugins folder.")
    val platform: String = "auto",
    @param:Comment(
        "Text of a console line that marks the server as started (case-insensitive, first match only), in addition " +
                "to the platform's own \"Done (…s)!\" line; on every platform the first answered status ping counts too."
    )
    val startedMessage: String = "",
    @param:Comment("Seconds the server gets to stop after the launcher received a stop signal, before it is killed.")
    val stopTimeoutSeconds: Long = 45,
    val ping: PingConfig = PingConfig(),
    @param:Comment(
        "Update surf plugins. Checks and downloads run while the server is online; verified jars wait in " +
                "plugins/.staged and are installed on the next start, before the server starts."
    )
    val autoUpdateSurfPlugins: Boolean = true,
    @param:Comment("Plugin ids the updater leaves alone.")
    val autoUpdateIgnoredPlugins: List<String> = listOf("surf-example-paper"),
    val updates: UpdateConfig = UpdateConfig(),
    @param:Comment("Log every updater diagnostic and stack trace (scanner, GitHub, cooldown).")
    val logGithubReleaseFetchFailures: Boolean = false,
) {
    companion object : SpongeYmlConfigClass<CoreLauncherConfig>(
        CoreLauncherConfig::class.java,
        Path("."),
        "core-launcher-config.yml"
    )
}

@ConfigSerializable
data class PingConfig(
    @param:Comment("Ping the server with Minecraft status requests and report UNREACHABLE/REACHABLE to the network.")
    val enabled: Boolean = true,
    @param:Comment("Host to ping. Empty: SERVER_IP from the environment (unless 0.0.0.0), else 127.0.0.1.")
    val host: String = "",
    @param:Comment("Port to ping. 0: SERVER_PORT from the environment; without one the pinger is off.")
    val port: Int = 0,
    val intervalSeconds: Long = 3,
    val timeoutMillis: Int = 1500,
    @param:Comment("Failed pings in a row before the server is reported as unreachable.")
    val failureThreshold: Int = 3,
)

@ConfigSerializable
data class UpdateConfig(
    @param:Comment(
        "Path or https URL of the network's plugin manifest (plugin id -> version, sha256, see docs/launcher.md). " +
                "With a manifest the launcher installs exactly those versions (also downgrades and missing plugins); " +
                "without one it takes the newest GitHub release within the installed major version and Minecraft line."
    )
    val manifest: String = "",
    @param:Comment("Without a manifest: also install a newer major version (normally skipped).")
    val allowMajorUpdates: Boolean = false,
    @param:Comment("Minutes between update checks while the server runs; 0 checks once after each start.")
    val checkIntervalMinutes: Long = 0,
    @param:Comment("Timeout of a single GitHub API request in seconds.")
    val requestTimeoutSeconds: Long = 20,
    @param:Comment("Timeout of a single jar download in seconds.")
    val downloadTimeoutSeconds: Long = 300,
    @param:Comment("Replaced jars kept in plugins/.old per plugin.")
    val backupRetention: Int = 1,
)
