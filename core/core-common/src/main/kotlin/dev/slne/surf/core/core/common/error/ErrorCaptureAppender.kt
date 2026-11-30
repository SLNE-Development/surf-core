package dev.slne.surf.core.core.common.error

import java.util.concurrent.atomic.AtomicBoolean
import org.apache.logging.log4j.Level
import org.apache.logging.log4j.LogManager
import org.apache.logging.log4j.core.Filter
import org.apache.logging.log4j.core.LogEvent
import org.apache.logging.log4j.core.Logger
import org.apache.logging.log4j.core.appender.AbstractAppender
import org.apache.logging.log4j.core.config.Property

/**
 * The server-wide capture hook (tickscope's `TickscopeAppender`): one appender on the root logger.
 * Paper, Velocity and Minestom (surf-api's console) all log through Log4j2, and so do the failures
 * of every plugin the server catches for them: "Could not pass event", scheduler task exceptions,
 * "Command exception", mccoroutine's exception log, … So errors of plugins that know nothing about
 * surf-core are captured too, attributed to the plugin whose code threw.
 *
 * It runs on the server thread, Netty threads, foreign plugin threads or Log4j2's async logger
 * thread. Rules taken over from tickscope:
 *
 * - a ThreadLocal reentrancy guard, a logging loop kills a server in seconds;
 * - only `event.thrown` is used for the stack, never the rendered text;
 * - nothing escapes [append] (`catch (Throwable)`), it would land in the server's logging path;
 * - the reporter's own logger is ignored.
 */
class ErrorCaptureAppender private constructor() :
    AbstractAppender(NAME, null as Filter?, null, true, Property.EMPTY_ARRAY) {

    private val entered = ThreadLocal.withInitial { false }
    private val attached = AtomicBoolean(false)

    private fun attach(): Boolean {
        if (!attached.compareAndSet(false, true)) return true
        return try {
            start()
            (LogManager.getRootLogger() as Logger).addAppender(this)
            true
        } catch (_: Throwable) {
            attached.set(false)
            false
        }
    }

    fun detach() {
        try {
            if (!attached.compareAndSet(true, false)) return
            (LogManager.getRootLogger() as Logger).removeAppender(this)
            stop()
        } catch (_: Throwable) {
            // Nothing left to do and nowhere safe to say it.
        }
    }

    override fun append(event: LogEvent) {
        if (entered.get()) return
        entered.set(true)
        try {
            capture(event)
        } catch (_: Throwable) {
            // Capture is never worth a failure of the server's logging.
        } finally {
            entered.set(false)
        }
    }

    private fun capture(event: LogEvent) {
        if (!event.level.isMoreSpecificThan(Level.WARN)) return
        val thrown = event.thrown ?: return
        val loggerName = event.loggerName.orEmpty()
        if (IGNORED_LOGGERS.any { loggerName.startsWith(it) }) return

        val message = runCatching { event.message?.formattedMessage }.getOrNull()
        val classified = LogLineClassifier.classify(message)
        // ERROR and above in general; WARN only for the failures the server catches for plugins
        // (Paper logs a failing scheduler task at WARN).
        if (!event.level.isMoreSpecificThan(Level.ERROR) && classified.capture == Capture.LOG) return

        val hooks = ErrorPlatformHooks.current
        val parameters = runCatching { event.message?.parameters }.getOrNull().orEmpty()
        val thread = event.threadName ?: Thread.currentThread().name

        var player = parameters.firstNotNullOfOrNull { runCatching { hooks.playerOf(it) }.getOrNull() }
        val tags = HashMap(classified.tags)
        if (classified.capture == Capture.COMMAND) {
            val running = runCatching { hooks.runningCommand(thread, event.timeMillis) }.getOrNull()
            if (running != null) {
                player = player ?: running.player
                tags.putIfAbsent("command", running.input.take(200))
            }
        }

        val report = SurfErrorReporter.reportDetailed(
            thrown,
            classified.capture,
            ErrorDetails(player = player, message = message, logger = loggerName, thread = thread, tags = tags),
        )

        // A surf-core command failed outside surf-core's suspend wrappers: the sender still gets
        // the code (next to the server's own "an unexpected error occurred").
        val ownPlugin = SurfErrorReporter.currentSetup?.ownPlugin
        if (!report.duplicate && classified.capture == Capture.COMMAND && player != null &&
            ownPlugin != null && report.attribution?.plugin == ownPlugin
        ) {
            runCatching { hooks.tellCommandFailure(player, report.code) }
        }
    }

    companion object {
        private const val NAME = "SurfCoreErrorCapture"

        private val IGNORED_LOGGERS = listOf(
            "surf-core-error-reporter",
            "dev.slne.surf.core.libs.sentry",
            "io.sentry",
        )

        /**
         * Attaches the appender if the server logs through Log4j2 core; `null` otherwise.
         */
        fun attachIfLog4j(platform: String): ErrorCaptureAppender? {
            val rootLogger = runCatching { LogManager.getRootLogger() }.getOrNull()
            if (rootLogger !is Logger) {
                SurfErrorReporter.log.info("No Log4j2 core logger on $platform, the log is not captured")
                return null
            }
            val appender = ErrorCaptureAppender()
            return appender.takeIf { it.attach() }
        }
    }
}
