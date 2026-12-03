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
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow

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

    val serverOnline = MutableStateFlow(false)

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
            runStartupUpdateCheck()
        }

        launcherLog("Starting Minecraft Server...")

        val environment = System.getenv()
        val startup = StartupCommand.build(config.serverStartupCommand, config.serverStartupArguments, environment)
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
        StartupCommand.prepareEnvironment(processBuilder.environment())

        val process = processBuilder.start()
        serverProcess = process

        launcherLog("Server process started")

        scope.launch {
            serverName()?.let { name ->
                notifier.publish(SurfEventFireRedisEvent(SurfServerStartEvent(serverName = name)))
            }
        }

        scope.launch { readConsole(process) }
        startPinger(process)

        process
    }

    private suspend fun runStartupUpdateCheck() {
        launcherLog("(Updater) Searching for plugin updates")
        try {
            withTimeoutOrNull(20.seconds) {
                PluginUpdater.start()
                true
            } ?: launcherLog(
                "(Updater) Plugin update check timed out after 20 seconds; continuing with server startup"
            )
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            launcherLog(
                "(Updater) Plugin update check failed: " +
                        "${exception.message ?: exception::class.simpleName}; continuing with server startup"
            )
            if (config.logGithubReleaseFetchFailures) {
                exception.printStackTrace()
            }
        }
    }

    private fun startedPattern(): Regex? {
        val configured = config.startedMessage.trim()
        if (configured.isNotEmpty()) {
            return Regex(Regex.escape(configured), RegexOption.IGNORE_CASE)
        }
        return platform?.defaultStartedPattern
    }

    private fun readConsole(process: Process) {
        val pattern = startedPattern()
        process.inputStream.bufferedReader().forEachLine { line ->
            println(line)

            if (online.get()) {
                return@forEachLine
            }

            extractStartupErrorPlugin(line)?.let { plugin ->
                startupErrorCounts.merge(plugin, 1, Int::plus)
            }

            if (pattern != null && pattern.containsMatchIn(line)) {
                scope.launch { markOnline("console") }
            }
        }
    }

    private fun startPinger(process: Process) {
        val pingConfig = config.ping
        if (!pingConfig.enabled) {
            return
        }

        val port = pingConfig.port.takeIf { it > 0 }
            ?: System.getenv("SERVER_PORT")?.trim()?.toIntOrNull()
        if (port == null) {
            launcherLog("No ping port (ping.port or SERVER_PORT); the reachability check is off")
            return
        }

        val host = pingConfig.host.trim().takeIf(String::isNotEmpty)
            ?: System.getenv("SERVER_IP")?.trim()?.takeUnless { it.isEmpty() || it == "0.0.0.0" }
            ?: "127.0.0.1"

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

        serverOnline.value = true
        launcherLog("Server is now online (detected by $source).")
        printStartupErrorReport()

        serverName()?.let { name ->
            notifier.publish(SurfEventFireRedisEvent(SurfServerOnlineEvent(serverName = name)))
        }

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
