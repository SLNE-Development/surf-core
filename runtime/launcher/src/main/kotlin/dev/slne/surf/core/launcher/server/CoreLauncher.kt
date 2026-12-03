package dev.slne.surf.core.launcher.server

import dev.slne.surf.api.standalone.SurfApiStandaloneBootstrap
import dev.slne.surf.core.api.event.SurfServerOnlineEvent
import dev.slne.surf.core.api.event.SurfServerStartEvent
import dev.slne.surf.core.api.event.redis.SurfEventFireRedisEvent
import dev.slne.surf.core.api.server.state.SurfServiceStatus
import dev.slne.surf.core.launcher.api.redis.ServiceStatusRedisEvent
import dev.slne.surf.core.launcher.server.config.CoreLauncherConfig
import dev.slne.surf.core.launcher.server.ping.MinecraftServerPinger
import dev.slne.surf.core.launcher.server.ping.ReachabilityTracker
import dev.slne.surf.core.launcher.server.platform.ServerIdentity
import dev.slne.surf.core.launcher.server.platform.ServerPlatform
import dev.slne.surf.core.launcher.server.updater.process.PluginUpdater
import java.nio.file.Path
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.system.exitProcess
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.*

private val secondDateTimeFormatter = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss")

val LOG_PREFIX
    get() =
        "\u001B[0;91m[${
            LocalDateTime.now().format(secondDateTimeFormatter)
        } CoreLauncher]\u001B[0m"

fun launcherLog(message: String) = println("$LOG_PREFIX $message")

object CoreLauncher {
    val pluginsPath: Path = Path.of("plugins")

    /** Set before the launcher stops the server itself, so its exit is not reported as a crash. */
    private val stopRequested = AtomicBoolean(false)
    private val cleanedUp = AtomicBoolean(false)
    private val online = AtomicBoolean(false)

    @Volatile
    var serverProcess: Process? = null
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var consoleJob: Job? = null
    private val updateChecksStarted = AtomicBoolean(false)

    /** Whether the launcher announces start/online (and the plugin therefore stays silent). */
    @Volatile
    private var announcesLifecycle = true

    private val UPDATE_FALLBACK_DELAY = 2.minutes

    private val startupErrorCounts = ConcurrentHashMap<String, Int>()
    private val errorLineRegex = Regex("""\[[^]]*ERROR[^]]*]:\s*(?:\[([^]]+)])?""")

    val config by lazy {
        CoreLauncherConfig.getConfig()
    }

    val platform: ServerPlatform? by lazy {
        ServerPlatform.detect(pluginsPath, config.platform).also { detected ->
            if (detected == null) {
                launcherLog(
                    "Could not detect the server platform (set platform: paper|velocity|minestom " +
                            "in core-launcher-config.yml); network notifications stay off"
                )
            } else {
                launcherLog("Platform: ${detected.id}")
            }
        }
    }

    val notifier = LauncherNotifier(pluginsPath, { platform }) { message -> launcherLog("(Redis) $message") }

    private val identityWarningShown = AtomicBoolean(false)

    /** The server name from the surf-core plugin's config, or `null` (then nothing is published). */
    fun serverName(): String? {
        val currentPlatform = platform ?: return null
        val name = ServerIdentity.readServerName(pluginsPath, currentPlatform)
        if (name == null && identityWarningShown.compareAndSet(false, true)) {
            launcherLog(
                "No server-name in ${ServerIdentity.configPath(pluginsPath, currentPlatform)} yet; " +
                        "network notifications are skipped until it is set"
            )
        }
        return name
    }

    /** Runs the server until it exits and returns its exit code. */
    suspend fun run(): Int {
        val process = try {
            launch()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            launcherLog("Could not start the server: ${exception.message ?: exception::class.simpleName}")
            exception.printStackTrace()
            cleanup()
            return 1
        }

        val exitCode = runInterruptible(Dispatchers.IO) { process.waitFor() }
        if (!stopRequested.get()) {
            // Print the server's last lines (e.g. a crash's stack trace) before exiting.
            withTimeoutOrNull(5.seconds) { consoleJob?.join() }
        }
        reportExit(exitCode)
        cleanup()
        return exitCode
    }

    private suspend fun launch(): Process = withContext(Dispatchers.IO) {
        startupErrorCounts.clear()

        SurfApiStandaloneBootstrap.bootstrap()
        // One shutdown hook only: the launcher's own (see main), which also shuts surf-api down.
        SurfApiStandaloneBootstrap.enable(false)

        PluginUpdater.warnAboutLegacyTokenInConfig()
        platform
        notifier.connectInBackground(scope)

        if (config.autoUpdateSurfPlugins) {
            applyStagedUpdates()
        }

        launcherLog("Starting Minecraft Server...")

        val pingTarget = pingTarget()
        val patterns = startedPatterns()
        // Without a way to tell "online", the plugin keeps announcing the server itself.
        announcesLifecycle = patterns.isNotEmpty() || pingTarget != null
        if (!announcesLifecycle) {
            launcherLog(
                "No started-message, platform default or ping port: the server announces its own " +
                        "start/online events; updates are checked ${UPDATE_FALLBACK_DELAY} after the start"
            )
        }

        val environment = System.getenv()
        val startup = StartupCommand.build(
            config.serverStartupCommand,
            config.serverStartupArguments,
            environment,
            marker = announcesLifecycle
        )
        if (startup.unresolvedPlaceholders.isNotEmpty()) {
            launcherLog(
                "Unknown environment variables in the startup command: " +
                        startup.unresolvedPlaceholders.joinToString()
            )
        }

        val processBuilder = ProcessBuilder(startup.command)
            .redirectInput(ProcessBuilder.Redirect.INHERIT)
            .redirectOutput(ProcessBuilder.Redirect.PIPE)
            .redirectError(ProcessBuilder.Redirect.INHERIT)
        StartupCommand.prepareEnvironment(processBuilder.environment(), marker = announcesLifecycle)

        val process = processBuilder.start()
        serverProcess = process
        if (stopRequested.get()) {
            // A stop signal arrived while the server was being started.
            process.destroy()
        }

        launcherLog("Server process started")

        if (announcesLifecycle) {
            scope.launch {
                serverName()?.let { name ->
                    notifier.publish(SurfEventFireRedisEvent(SurfServerStartEvent(serverName = name)))
                }
            }
        }

        consoleJob = scope.launch { readConsole(process, patterns) }
        pingTarget?.let { (host, port) -> startPinger(process, host, port) }

        // Update checks must not depend on the online detection: start them anyway after a while.
        scope.launch {
            delay(UPDATE_FALLBACK_DELAY)
            startUpdateChecks()
        }

        process
    }

    /** Start path: installs only what an earlier run staged; no network. */
    private fun applyStagedUpdates() {
        try {
            PluginUpdater.applyStagedUpdates()
        } catch (exception: Exception) {
            launcherLog(
                "(Updater) Installing staged updates failed: " +
                        "${exception.message ?: exception::class.simpleName}; continuing with server startup"
            )
            if (config.logGithubReleaseFetchFailures) {
                exception.printStackTrace()
            }
        }
    }

    /** The configured text and the platform's own started line; either one marks the server online. */
    private fun startedPatterns(): List<Regex> = listOfNotNull(
        config.startedMessage.trim().takeIf(String::isNotEmpty)
            ?.let { Regex(Regex.escape(it), RegexOption.IGNORE_CASE) },
        platform?.defaultStartedPattern
    )

    private fun readConsole(process: Process, patterns: List<Regex>) {
        process.inputStream.bufferedReader().forEachLine { line ->
            println(line)

            if (online.get()) {
                return@forEachLine
            }

            extractStartupErrorPlugin(line)?.let { plugin ->
                startupErrorCounts.merge(plugin, 1, Int::plus)
            }

            if (patterns.any { it.containsMatchIn(line) }) {
                scope.launch { markOnline("console") }
            }
        }
    }

    private fun pingTarget(): Pair<String, Int>? {
        val pingConfig = config.ping
        if (!pingConfig.enabled) {
            return null
        }

        val port = pingConfig.port.takeIf { it > 0 }
            ?: System.getenv("SERVER_PORT")?.trim()?.toIntOrNull()
        if (port == null) {
            launcherLog("No ping port (ping.port or SERVER_PORT); the reachability check is off")
            return null
        }

        val host = pingConfig.host.trim().takeIf(String::isNotEmpty)
            ?: System.getenv("SERVER_IP")?.trim()?.takeUnless { it.isEmpty() || it == "0.0.0.0" }
            ?: "127.0.0.1"
        return host to port
    }

    private fun startPinger(process: Process, host: String, port: Int) {
        val pingConfig = config.ping
        val pinger = MinecraftServerPinger(
            host = host,
            port = port,
            interval = pingConfig.intervalSeconds.coerceAtLeast(1).seconds,
            timeoutMillis = pingConfig.timeoutMillis.coerceAtLeast(100),
            failureThreshold = pingConfig.failureThreshold.coerceAtLeast(1)
        )

        scope.launch {
            pinger.monitor(
                isAlive = { process.isAlive && !stopRequested.get() },
                isOnline = { online.get() },
                onFirstReachable = { markOnline("status ping") },
                onTransition = { transition ->
                    val status = when (transition) {
                        ReachabilityTracker.Transition.BECAME_UNREACHABLE -> SurfServiceStatus.UNREACHABLE
                        ReachabilityTracker.Transition.BECAME_REACHABLE -> SurfServiceStatus.REACHABLE
                    }
                    launcherLog(
                        if (status == SurfServiceStatus.UNREACHABLE) "Minecraft server is unreachable ($host:$port)"
                        else "Minecraft server is reachable again"
                    )
                    publishStatus(status)
                }
            )
        }
    }

    private suspend fun markOnline(source: String) {
        if (!online.compareAndSet(false, true)) {
            return
        }

        launcherLog("Server is now online (detected by $source).")
        printStartupErrorReport()

        if (announcesLifecycle) {
            serverName()?.let { name ->
                notifier.publish(SurfEventFireRedisEvent(SurfServerOnlineEvent(serverName = name)))
            }
        }

        startUpdateChecks()

        scope.launch {
            try {
                PluginUpdater.checkForCoreLauncherUpdate()
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                launcherLog(
                    "(GitHub) Core launcher update check failed: " +
                            (exception.message ?: exception::class.simpleName.orEmpty())
                )
                if (config.logGithubReleaseFetchFailures) {
                    exception.printStackTrace()
                }
            }
        }
    }

    private fun startUpdateChecks() {
        if (config.autoUpdateSurfPlugins && updateChecksStarted.compareAndSet(false, true)) {
            PluginUpdater.startBackgroundChecks(scope)
        }
    }

    private suspend fun publishStatus(status: SurfServiceStatus) {
        val name = serverName() ?: return
        notifier.publish(ServiceStatusRedisEvent(serviceName = name, status = status))
    }

    /** Called by `main` once the server exited: reports a crash before anything is torn down. */
    private suspend fun reportExit(exitCode: Int) {
        if (stopRequested.get()) {
            launcherLog("Minecraft server stopped (exit code $exitCode)")
            return
        }

        if (exitCode == 0) {
            launcherLog("Minecraft server stopped")
            return
        }

        launcherLog("Minecraft server crashed (exit code $exitCode)!")
        publishStatus(SurfServiceStatus.CRASHED)
    }

    /**
     * Shutdown hook: the launcher was asked to stop (SIGTERM to the launcher only, e.g. `docker
     * stop`). Stops the server first; every later step runs on its own.
     */
    fun stopFromSignal() {
        stopRequested.set(true)
        launcherLog("Shutting down launcher/server...")

        val process = serverProcess
        if (process != null && process.isAlive) {
            runCatching {
                process.destroy()
                val timeout = config.stopTimeoutSeconds.coerceAtLeast(1)
                if (!process.waitFor(timeout, TimeUnit.SECONDS)) {
                    launcherLog("Server did not stop within $timeout seconds, killing it")
                    process.destroyForcibly()
                    process.waitFor(10, TimeUnit.SECONDS)
                }
            }.onFailure { launcherLog("Stopping the server failed: ${it.message ?: it::class.simpleName}") }
        }

        cleanup()
    }

    val wasStopRequested: Boolean get() = stopRequested.get()

    /** Idempotent: monitor coroutines, Redis, surf-api. Never waits for the server. */
    fun cleanup() {
        if (!cleanedUp.compareAndSet(false, true)) {
            return
        }

        attempt("cancel monitors") { scope.cancel() }
        attempt("close Redis") { notifier.close() }
        runCatching {
            runBlocking {
                withTimeoutOrNull(5000.milliseconds) { SurfApiStandaloneBootstrap.shutdown() }
            }
        }.onFailure { launcherLog("surf-api shutdown failed: ${it.message ?: it::class.simpleName}") }
    }

    private inline fun attempt(step: String, block: () -> Unit) {
        try {
            block()
        } catch (exception: Exception) {
            launcherLog("Shutdown step '$step' failed: ${exception.message ?: exception::class.simpleName}")
        }
    }

    private val pluginMappings = mapOf(
        "ModernPluginLoadingStrategy" to "Plugin Loader"
    )

    private fun extractStartupErrorPlugin(line: String): String? {
        val match = errorLineRegex.find(line) ?: return null
        val pluginName = match.groupValues.getOrNull(1)?.takeIf { it.isNotBlank() }
        return pluginName?.let { pluginMappings[it] ?: it } ?: "Server"
    }

    private fun printStartupErrorReport() {
        if (startupErrorCounts.isEmpty()) {
            return
        }

        val total = startupErrorCounts.values.sum()
        launcherLog("Started with $total error(s):")

        startupErrorCounts.entries
            .sortedByDescending { it.value }
            .forEach { (plugin, count) ->
                launcherLog("  - $plugin: $count Errors")
            }
    }
}

fun main() {
    LauncherLogging.install()

    val hook = thread(start = false, name = "core-launcher-shutdown") { CoreLauncher.stopFromSignal() }
    Runtime.getRuntime().addShutdownHook(hook)

    val exitCode = runBlocking { CoreLauncher.run() }

    if (CoreLauncher.wasStopRequested) {
        // The shutdown hook owns this exit; the JVM is already shutting down.
        return
    }

    try {
        Runtime.getRuntime().removeShutdownHook(hook)
    } catch (_: IllegalStateException) {
        // Shutdown already in progress.
    }
    exitProcess(exitCode)
}
