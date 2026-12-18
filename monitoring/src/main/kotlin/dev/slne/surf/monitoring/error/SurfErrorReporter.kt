package dev.slne.surf.monitoring.error

import dev.slne.surf.monitoring.loki.LogErrorInfo
import dev.slne.surf.monitoring.metrics.SurfMetrics
import dev.slne.surf.monitoring.privacy.LogPrivacy
import io.sentry.Sentry
import io.sentry.SentryEvent
import io.sentry.SentryLevel
import io.sentry.SentryOptions
import io.sentry.SendFireAndForgetEnvelopeSender
import io.sentry.SystemOutLogger
import io.sentry.exception.ExceptionMechanismException
import io.sentry.protocol.Mechanism
import io.sentry.protocol.Message
import io.sentry.protocol.SentryId
import io.sentry.protocol.User
import java.nio.file.Path
import java.util.*
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.logging.Level
import java.util.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineName

/**
 * The error reporter (merge plan §10, docs/error-reporting.md).
 *
 * It only captures and enriches; storage, grouping, alerting and the UI are GlitchTip's (or any
 * Sentry-compatible server's). Every capture hook of a server ends up in [report]: the Log4j2
 * appender on the root logger, the chained default uncaught-exception handler, the coroutine
 * handlers and the host's command, listener, connection and RPC wrappers. Each event is tagged
 * with the causing plugin and the host's feature (see [ErrorAttribution]), the server, its
 * category, the platform, the capture hook, the thread and the player when known.
 *
 * The host describes itself with a [Setup] (surf-core: one per platform). The DSN comes from the
 * environment variable `<prefix>`[DSN_ENV] (surf-core: `SURF_CORE_SENTRY_DSN`). Without it nothing
 * leaves the server: errors are only logged (they still get a code). With it, the SDK keeps unsent
 * events in a disk cache in the plugin folder and retries them every `<prefix>`[RETRY_INTERVAL_ENV]
 * seconds, so an event caught while GlitchTip is unreachable arrives once it is back.
 *
 * The code players see is the first eight characters of the event id, upper case, also set as the
 * tag `code`.
 */
object SurfErrorReporter {
    /** The environment variables, after [Setup.envPrefix]. */
    const val DSN_ENV = "SENTRY_DSN"
    const val ENVIRONMENT_ENV = "SENTRY_ENVIRONMENT"
    const val DEBUG_ENV = "SENTRY_DEBUG"
    const val RETRY_INTERVAL_ENV = "SENTRY_RETRY_SECONDS"

    /** Folder of the disk cache below the plugin's data folder. */
    const val CACHE_FOLDER = "sentry-cache"

    private const val DEFAULT_ENVIRONMENT = "production"
    private const val DEFAULT_RETRY_SECONDS = 60L
    private const val CODE_LENGTH = 8
    private const val MAX_MESSAGE = 2000

    /** Events of one fingerprint per minute that are sent; more are only counted (error storms). */
    private const val MAX_PER_FINGERPRINT_PER_MINUTE = 20

    /** Command and connection failures, per fingerprint and player, see [ErrorThrottle]. */
    private const val MAX_PER_PLAYER_PER_MINUTE = 5

    // java.util.logging on purpose: it is available on every platform without surf-api, and the
    // appender ignores this logger, so a reporter problem can never feed itself.
    internal val log: Logger = Logger.getLogger(LOGGER_NAME)

    /** The reporter's own logger; the capture and Loki appenders ignore it. */
    const val LOGGER_NAME = "surf-error-reporter"

    /**
     * Where the reporter runs: what the host (surf-core's platform plugin, …) tells about itself.
     *
     * @property platform `paper`, `velocity`, `minestom` or `microservice`
     * @property ownPlugin the host's plugin name on this platform (e.g. `surf-core-paper`)
     * @property dataDirectory the plugin folder; the disk cache goes to [CACHE_FOLDER] below it
     * @property release the release of every event (`surf-core@3.0.0`)
     * @property envPrefix prefix of the environment variables (`SURF_CORE_` → `SURF_CORE_SENTRY_DSN`)
     * @property server the server name, `null` while unknown (it is read per event)
     * @property serverCategory the server category, `null` while unknown
     * @property ownerOf which plugin defined a class, see [PluginOwnerLookup]
     * @property isFramework plugins blamed only when no other plugin is on the stack
     * @property featureOf the host's feature a class belongs to (the `feature` tag), if any
     * @property pluginNames the names of the loaded plugins, see [PluginOwnerLookup.pluginNames]
     */
    data class Setup(
        val platform: String,
        val ownPlugin: String,
        val dataDirectory: Path,
        val release: String = "unknown",
        val envPrefix: String = "SURF_",
        val server: () -> String? = { null },
        val serverCategory: () -> String? = { null },
        val ownerOf: (String) -> String? = { null },
        val isFramework: (String) -> Boolean = ErrorAttribution::isFrameworkPlugin,
        val featureOf: (String) -> String? = { null },
        val pluginNames: () -> Collection<String> = { emptyList() },
    )

    /** A finished report: the [code] the player sees and what the stack told about the cause. */
    data class Report(val code: String, val attribution: Attribution?, val duplicate: Boolean)

    @Volatile
    private var setup: Setup? = null

    @Volatile
    private var sending = false

    private var options: SentryOptions? = null
    private var retryExecutor: ScheduledExecutorService? = null
    private var uncaughtHandler: ChainedUncaughtHandler? = null
    // Not typed as ErrorCaptureAppender: that class needs log4j-core, which the microservice or a
    // future platform may not have; it is only loaded when attaching.
    private var detachAppender: (() -> Unit)? = null

    private val reported = ReportedThrowables()
    private val throttle = ErrorThrottle(MAX_PER_FINGERPRINT_PER_MINUTE, MAX_PER_PLAYER_PER_MINUTE)

    /** Whether events are sent to a Sentry server (a DSN is configured and the SDK started). */
    val isSending: Boolean get() = sending

    /**
     * Starts error reporting on this server: the SDK (if a DSN is set), the chained uncaught
     * exception handler and, if [captureLog] is set and the server logs through Log4j2, the
     * appender on the root logger. Safe to call once; later calls are ignored.
     */
    @Synchronized
    fun install(setup: Setup, captureLog: Boolean = true, environment: (String) -> String? = System::getenv) {
        if (this.setup != null) return
        this.setup = setup

        val env: (String) -> String? = { name -> environment(setup.envPrefix + name) }
        val dsn = env(DSN_ENV)?.trim().orEmpty()
        if (dsn.isEmpty()) {
            log.info("${setup.envPrefix}$DSN_ENV is not set: errors are logged with a code but not sent anywhere.")
        } else {
            runCatching { startSdk(setup, dsn, env) }
                .onFailure { log.log(Level.WARNING, "Could not start error reporting, errors are only logged", it) }
        }

        uncaughtHandler = ChainedUncaughtHandler { thread, throwable ->
            report(throwable, Capture.UNCAUGHT, ErrorDetails(thread = thread.name))
        }.also { it.install() }

        if (captureLog) {
            detachAppender = try {
                ErrorCaptureAppender.attachIfLog4j(setup.platform)?.let { appender -> { appender.detach() } }
            } catch (_: LinkageError) {
                log.info("No Log4j2 core on ${setup.platform}, the log is not captured")
                null
            }
        }
    }

    private fun startSdk(setup: Setup, dsn: String, environment: (String) -> String?) {
        val cacheDirectory = setup.dataDirectory.resolve(CACHE_FOLDER).toAbsolutePath()
        var sentryOptions: SentryOptions? = null
        Sentry.init({ it: SentryOptions ->
            configure(it, dsn, cacheDirectory, setup.release, environment)
            sentryOptions = it
        }, true)
        options = sentryOptions
        sending = Sentry.isEnabled()

        val retrySeconds = environment(RETRY_INTERVAL_ENV)?.toLongOrNull()?.coerceAtLeast(1) ?: DEFAULT_RETRY_SECONDS
        retryExecutor = Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "surf-sentry-retry").apply { isDaemon = true }
        }.also { executor ->
            // The first run sends what the last run of the server could not.
            executor.scheduleWithFixedDelay(::sendCached, 0, retrySeconds, TimeUnit.SECONDS)
        }
        log.info("Error reporting to Sentry/GlitchTip enabled (release ${setup.release}, cache $cacheDirectory)")
    }

    private fun configure(
        sentryOptions: SentryOptions,
        dsn: String,
        cacheDirectory: Path,
        release: String,
        environment: (String) -> String?,
    ) {
        sentryOptions.apply {
            this.dsn = dsn
            this.environment = environment(ENVIRONMENT_ENV)?.takeUnless { it.isBlank() } ?: DEFAULT_ENVIRONMENT
            this.release = release
            cacheDirPath = cacheDirectory.toString()
            maxCacheItems = 200
            // Our own handler is chained and attributes the event; the SDK's would replace it.
            isEnableUncaughtExceptionHandler = false
            isAttachStacktrace = false
            isSendDefaultPii = false
            addInAppInclude("dev.slne.surf")
            // The SDK turns the throwable into exception values after buildEvent; those messages
            // (Bukkit's CommandException carries the command line, a ConnectException the address)
            // get the same redaction as the event message.
            beforeSend = SentryOptions.BeforeSendCallback { event, _ -> redactExceptions(event) }
            if (environment(DEBUG_ENV).toBoolean()) {
                isDebug = true
                setLogger(SystemOutLogger())
            }
        }
    }

    /** [event] with IP addresses and private command arguments removed from its exception values. */
    internal fun redactExceptions(event: SentryEvent): SentryEvent {
        event.exceptions?.forEach { exception ->
            exception.value?.let { exception.value = LogPrivacy.logLine(it) }
        }
        return event
    }

    /** Sends the events of the disk cache that could not be sent before. */
    private fun sendCached() {
        val sentryOptions = options ?: return
        try {
            SendFireAndForgetEnvelopeSender { sentryOptions.cacheDirPath }
                .create(Sentry.getCurrentScopes(), sentryOptions)
                ?.send()
        } catch (t: Throwable) {
            log.log(Level.FINE, "Retrying cached error events failed", t)
        }
    }

    /**
     * Stops the hooks and flushes what is still queued (waiting at most two seconds). The disk
     * cache keeps what could not be sent for the next start.
     */
    @Synchronized
    fun shutdown() {
        detachAppender?.invoke()
        detachAppender = null
        uncaughtHandler?.restore()
        uncaughtHandler = null
        retryExecutor?.shutdownNow()
        retryExecutor = null
        if (sending) {
            runCatching { Sentry.flush(2_000) }
            runCatching { Sentry.close() }
        }
        sending = false
        options = null
        setup = null
    }

    /**
     * Reports [throwable] and returns the code for the player. Never throws. A throwable that (or
     * whose cause) was already reported is not sent again and keeps its first code.
     */
    fun report(throwable: Throwable, capture: Capture, details: ErrorDetails = ErrorDetails()): String =
        reportDetailed(throwable, capture, details).code

    /**
     * [report], also returning the attribution and whether the throwable was a duplicate.
     */
    fun reportDetailed(throwable: Throwable, capture: Capture, details: ErrorDetails = ErrorDetails()): Report {
        reported.codeOf(throwable)?.let { return Report(it, null, duplicate = true) }

        val eventId = SentryId()
        var code = codeOf(eventId)
        val current = setup

        if (isNoise(throwable, capture, details, current)) {
            // Not remembered as reported: if the same throwable later fails a command or an RPC
            // call, that report must still be sent.
            val attribution = runCatching { attribute(throwable, current) }.getOrNull()
            runCatching {
                SurfMetrics.errorCaptured(attribution?.let { pluginOf(details, it, current) } ?: "unknown", capture.id)
            }
            return Report(code, attribution, duplicate = false)
        }
        reported.remember(throwable, code)

        return try {
            val attribution = attribute(throwable, current)
            val decision = if (sending && current != null) {
                throttle.admit(capture, attribution.fingerprint, details.player?.uuid, code)
            } else {
                null
            }
            if (decision != null && decision.code != code) {
                // a throttled repeat: the player gets the code of the event that was sent
                code = decision.code
                reported.remember(throwable, code)
            }
            val plugin = pluginOf(details, attribution, current)
            reported.rememberPlugin(throwable, plugin)
            SurfMetrics.errorCaptured(plugin, capture.id)
            if (decision?.send == true && current != null) {
                Sentry.captureEvent(buildEvent(eventId, code, throwable, capture, details, attribution, current))
            }
            Report(code, attribution, duplicate = false)
        } catch (t: Throwable) {
            log.log(Level.WARNING, "Could not report an error (code $code)", t)
            Report(code, null, duplicate = false)
        }
    }

    /**
     * Reports a failure that has no exception of its own (one of surf-core's connection failures):
     * a [ReportedFailure] with [message] is created here, so its stack points at the caller.
     */
    fun reportFailure(message: String, capture: Capture, details: ErrorDetails = ErrorDetails()): String =
        report(ReportedFailure(message), capture, details.copy(message = details.message ?: message))

    /**
     * Reports one of surf-core's connection failures (the player is kicked with the returned code)
     * and logs it with the code, so the code can also be found in the server log.
     */
    fun reportConnectionFailure(player: UUID, name: String?, staffMessage: String): String {
        val code = reportFailure(
            staffMessage,
            Capture.CONNECTION,
            ErrorDetails(feature = "player", player = ErrorPlayer(player, name)),
        )
        log.warning("Connection failure of ${name ?: player} (code $code): $staffMessage")
        return code
    }

    /**
     * A handler for a surf-core coroutine scope: failures are reported (tagged with [feature]) and
     * logged with their code instead of reaching the thread's uncaught handler.
     */
    fun coroutineHandler(feature: String? = null): CoroutineExceptionHandler =
        CoroutineExceptionHandler { context, throwable ->
            if (throwable is CancellationException) return@CoroutineExceptionHandler
            val name = context[CoroutineName]?.name
            val code = report(
                throwable,
                Capture.COROUTINE,
                ErrorDetails(feature = feature, tags = listOfNotNull(name?.let { "coroutine" to it }).toMap()),
            )
            log.log(Level.SEVERE, "Uncaught exception in coroutine ${name ?: ""} (code $code)", throwable)
        }

    /** The code of an event: its first eight characters, upper case. */
    fun codeOf(eventId: SentryId): String = eventId.toString().take(CODE_LENGTH).uppercase(Locale.ROOT)

    private fun buildEvent(
        eventId: SentryId,
        code: String,
        throwable: Throwable,
        capture: Capture,
        details: ErrorDetails,
        attribution: Attribution,
        setup: Setup,
    ): SentryEvent {
        val thread = details.thread ?: Thread.currentThread().name
        val mechanism = Mechanism().apply {
            type = "surf-core.${capture.id}"
            isHandled = capture.handled
        }
        val event = SentryEvent(ExceptionMechanismException(mechanism, throwable, Thread.currentThread()))
        event.eventId = eventId
        event.level = if (capture == Capture.UNCAUGHT && throwable is Error) SentryLevel.FATAL else SentryLevel.ERROR
        event.fingerprints = attribution.fingerprint
        event.serverName = setup.server()
        event.logger = details.logger

        details.message?.let { text ->
            event.message = Message().apply { formatted = LogPrivacy.logLine(text).take(MAX_MESSAGE) }
        }
        details.player?.let { player ->
            event.user = User().apply {
                id = player.uuid.toString()
                username = player.name
            }
            event.setTag("player.uuid", player.uuid.toString())
            player.name?.let { event.setTag("player.name", it) }
        }

        event.setTag("code", code)
        event.setTag("capture", capture.id)
        event.setTag("platform", setup.platform)
        event.setTag("thread", thread)
        event.setTag("plugin", pluginOf(details, attribution, setup))
        attribution.entrypointPlugin?.let { event.setTag("plugin.entrypoint", it) }
        (details.feature ?: attribution.feature)?.let { event.setTag("feature", it) }
        setup.server()?.let { event.setTag("server", it) }
        setup.serverCategory()?.let { event.setTag("server.category", it) }
        details.tags.forEach { (key, value) ->
            // no private messages, passwords or IP addresses in a report
            event.setTag(key, if (key == "command") LogPrivacy.commandLine(value) else LogPrivacy.redactAddresses(value))
        }
        return event
    }

    // Before the server knows its plugins (Paper's bootstrap) no class can be attributed; a
    // stack through surf-core's own packages is still surf-core's.
    private fun pluginOf(details: ErrorDetails, attribution: Attribution, setup: Setup?): String =
        details.plugin ?: attribution.plugin ?: details.tags["plugin.reported"]
            ?: setup?.ownPlugin?.takeIf { attribution.feature != null } ?: "unknown"

    /** See [ErrorNoise]. When in doubt (the check itself fails) the error is sent. */
    private fun isNoise(throwable: Throwable, capture: Capture, details: ErrorDetails, setup: Setup?): Boolean =
        runCatching {
            ErrorNoise.isNoise(
                throwable,
                capture,
                details,
                setup?.ownerOf ?: { null },
                setup?.isFramework ?: ErrorAttribution::isFrameworkPlugin,
                setup?.featureOf ?: { null },
            )
        }.getOrDefault(false)

    private fun attribute(throwable: Throwable, setup: Setup?): Attribution = ErrorAttribution.resolve(
        throwable,
        setup?.ownerOf ?: { null },
        setup?.isFramework ?: ErrorAttribution::isFrameworkPlugin,
        setup?.featureOf ?: { null },
    )

    /** The plugin that defined [className] according to the host, if any. Never throws. */
    fun ownerOf(className: String): String? = runCatching { setup?.ownerOf?.invoke(className) }.getOrNull()

    /** The names of the loaded plugins according to the host. Never throws. */
    fun pluginNames(): Collection<String> = runCatching { setup?.pluginNames?.invoke() }.getOrNull().orEmpty()

    /** The host's own plugin name, `null` before [install]. */
    val ownPlugin: String? get() = setup?.ownPlugin

    /**
     * The code and blamed plugin of [throwable] for a log line shipped to Loki: from its report if
     * it (or a cause) was reported, otherwise the plugin from its stack and no code. Never throws.
     */
    fun logInfoOf(throwable: Throwable): LogErrorInfo? = try {
        reported.entryOf(throwable)?.let { LogErrorInfo(it.code, it.plugin) } ?: run {
            val current = setup
            val attribution = attribute(throwable, current)
            LogErrorInfo(null, attribution.plugin ?: current?.ownPlugin?.takeIf { attribution.feature != null })
        }
    } catch (_: Throwable) {
        null
    }

    internal val currentSetup: Setup? get() = setup
}

/**
 * A failure surf-core reports without an exception of its own, such as a player who could not be
 * connected. The stack trace is the place that reported it.
 */
class ReportedFailure(message: String) : RuntimeException(message)
