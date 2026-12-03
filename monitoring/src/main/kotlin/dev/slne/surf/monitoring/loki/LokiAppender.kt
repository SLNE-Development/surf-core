package dev.slne.surf.monitoring.loki

import dev.slne.surf.monitoring.error.ErrorPlatformHooks
import dev.slne.surf.monitoring.error.SurfErrorReporter
import java.util.*
import java.util.concurrent.atomic.AtomicBoolean
import org.apache.logging.log4j.Level
import org.apache.logging.log4j.LogManager
import org.apache.logging.log4j.core.Filter
import org.apache.logging.log4j.core.LogEvent
import org.apache.logging.log4j.core.Logger
import org.apache.logging.log4j.core.appender.AbstractAppender
import org.apache.logging.log4j.core.config.Property

/**
 * Hands every log line of the process (the server and all its plugins) to the [LokiShipper]: one
 * appender on the root logger, next to the error capture appender.
 *
 * Same rules as `ErrorCaptureAppender`: a ThreadLocal reentrancy guard, nothing escapes
 * [append], monitoring's and the reporter's own loggers are ignored. [append] only copies the
 * event (and its ThreadContext) into a [LogLine]; everything else happens on the shipping thread.
 */
class LokiAppender private constructor(
    private val shipper: LokiShipper,
) : AbstractAppender(NAME, null as Filter?, null, true, Property.EMPTY_ARRAY) {

    private val entered = ThreadLocal.withInitial { false }
    private val attached = AtomicBoolean(false)

    @Volatile
    private var minimumLevel: Level = Level.INFO

    fun minimumLevel(name: String) {
        minimumLevel = Level.toLevel(name, Level.INFO)
    }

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
            if (!event.level.isMoreSpecificThan(minimumLevel)) return
            val loggerName = event.loggerName.orEmpty()
            if (loggerName == LokiShipper.LOGGER_NAME || loggerName == SurfErrorReporter.LOGGER_NAME) return
            if (shipper.options.excludes(loggerName)) return
            shipper.offer(toLine(event, loggerName))
        } catch (_: Throwable) {
            // Shipping is never worth a failure of the server's logging.
        } finally {
            entered.set(false)
        }
    }

    private fun toLine(event: LogEvent, loggerName: String): LogLine {
        val instant = event.instant
        val nanos = instant.epochSecond * 1_000_000_000L + instant.nanoOfSecond
        val message = event.message
        return LogLine(
            epochNanos = nanos,
            level = event.level.name(),
            logger = loggerName,
            thread = event.threadName ?: Thread.currentThread().name,
            message = message?.formattedMessage.orEmpty(),
            thrown = event.thrown,
            player = message?.parameters?.let(::playerOf),
            context = contextOf(event),
        )
    }

    /** The ThreadContext (MDC) of [event]: plugins log `fingerprint.result=success` this way. */
    private fun contextOf(event: LogEvent): Map<String, String> {
        val data = event.contextData ?: return emptyMap()
        if (data.isEmpty) return emptyMap()
        val out = LinkedHashMap<String, String>(data.size())
        data.forEach<Any?> { key, value -> if (value != null) out[key] = value.toString() }
        return out
    }

    private fun playerOf(parameters: Array<out Any?>): String? {
        val hooks = ErrorPlatformHooks.current
        for (parameter in parameters) {
            when (parameter) {
                null -> continue
                is UUID -> return parameter.toString()
                else -> hooks.playerOf(parameter)?.let { return it.uuid.toString() }
            }
        }
        return null
    }

    companion object {
        private const val NAME = "SurfLoki"

        /** Attaches an appender feeding [shipper] if the server logs through Log4j2 core; `null` otherwise. */
        fun attachIfLog4j(shipper: LokiShipper): LokiAppender? {
            val rootLogger = runCatching { LogManager.getRootLogger() }.getOrNull()
            if (rootLogger !is Logger) return null
            return LokiAppender(shipper).takeIf { it.attach() }
        }
    }
}
