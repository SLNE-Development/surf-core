package dev.slne.surf.monitoring.loki

import dev.slne.surf.monitoring.MonitoringIdentity
import dev.slne.surf.monitoring.metrics.SurfMetrics
import dev.slne.surf.monitoring.privacy.LogPrivacy
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.*
import java.util.logging.Level
import java.util.logging.Logger

/**
 * Batches log lines and pushes them to Loki on its own daemon thread.
 *
 * - [offer] never blocks: the buffer is bounded ([LokiOptions.bufferSize]); when it is full the
 *   oldest line is dropped and counted (`surf_core_log_lines_dropped_total`).
 * - A batch is sent when [LokiOptions.batchSize] lines are waiting or [LokiOptions.flushMillis]
 *   passed. A failed push puts the batch back in front (the buffer bound still applies) and waits
 *   with exponential backoff up to 30 seconds; new lines do not cut the backoff short. Loki being
 *   unreachable, overloaded (429, 5xx) or refusing the credentials or URL (401, 403, 404) counts
 *   as a failed push; Loki rejecting the batch itself (any other 4xx) drops it instead of retrying
 *   forever. Warnings about refused pushes are logged at most once a minute.
 */
class LokiShipper(
    private val identity: () -> MonitoringIdentity,
    private val transport: Transport,
    options: LokiOptions = LokiOptions(),
    private val errorInfo: (Throwable) -> LogErrorInfo? = { null },
    private val pluginOf: (String) -> String? = { null },
) {
    /** Sends one gzip'd push body; returns the HTTP status. Throws on a connection failure. */
    fun interface Transport {
        fun push(gzipBody: ByteArray): Int
    }

    @Volatile
    var options: LokiOptions = options
        set(value) {
            field = value
            synchronized(lock) { trim() }
        }

    private val lock = Object()
    private val buffer = ArrayDeque<LogLine>()

    @Volatile
    private var running = false
    private var thread: Thread? = null

    /** The current backoff after failed pushes, 0 while pushes succeed. Read by [offer]. */
    @Volatile
    private var backoffMillis = 0L

    /** When a refused push was last logged, and how many were not logged since. */
    private var lastWarningMillis = 0L
    private var suppressedWarnings = 0

    val buffered: Int get() = synchronized(lock) { buffer.size }

    fun start() {
        if (running) return
        running = true
        SurfMetrics.gauge("log.buffer.lines") { buffered }
        thread = Thread(::run, "surf-loki-shipper").apply {
            isDaemon = true
            start()
        }
    }

    /** Queues [line]; drops the oldest line when the buffer is full. Never blocks for long. */
    fun offer(line: LogLine) {
        synchronized(lock) {
            buffer.addLast(line)
            trim()
            // during a backoff a full batch must not wake the shipper early
            if (backoffMillis == 0L && buffer.size >= options.batchSize) lock.notifyAll()
        }
    }

    private fun trim() {
        var dropped = 0
        while (buffer.size > options.bufferSize) {
            buffer.removeFirst()
            dropped++
        }
        if (dropped > 0) SurfMetrics.logLinesDropped(dropped)
    }

    private fun run() {
        while (running) {
            val batch = synchronized(lock) {
                try {
                    val backoff = backoffMillis
                    if (backoff > 0) {
                        // wait out the whole backoff, whatever wakes the lock meanwhile
                        val until = System.nanoTime() + backoff * 1_000_000
                        while (running) {
                            val left = (until - System.nanoTime()) / 1_000_000
                            if (left <= 0) break
                            lock.wait(left)
                        }
                    } else if (buffer.size < options.batchSize) {
                        lock.wait(options.flushMillis.coerceAtLeast(1))
                    }
                } catch (_: InterruptedException) {
                    // stop() or shutdown: flush what is there below.
                }
                take()
            }
            if (batch.isEmpty()) continue
            if (send(batch)) {
                backoffMillis = 0
            } else {
                requeue(batch)
                backoffMillis = (backoffMillis * 2).coerceIn(1_000, 30_000)
            }
        }
    }

    private fun take(): List<LogLine> {
        val count = minOf(buffer.size, options.batchSize)
        if (count == 0) return emptyList()
        val batch = ArrayList<LogLine>(count)
        repeat(count) { batch += buffer.removeFirst() }
        return batch
    }

    private fun requeue(batch: List<LogLine>) = synchronized(lock) {
        for (line in batch.asReversed()) buffer.addFirst(line)
        trim()
    }

    /** `true` when the batch is done with (sent or rejected for good). */
    private fun send(batch: List<LogLine>): Boolean {
        val status = try {
            transport.push(LokiPushBody.gzip(LokiPushBody.build(identity(), redacted(batch), errorInfo, pluginOf)))
        } catch (e: Exception) {
            SurfMetrics.logPushFailed()
            if (backoffMillis == 0L) log.log(Level.FINE, "Pushing logs to Loki failed", e)
            return false
        }
        return when {
            status in 200..299 -> {
                SurfMetrics.logLinesShipped(batch.size)
                true
            }

            status == 429 || status >= 500 -> {
                SurfMetrics.logPushFailed()
                false
            }

            // credentials or URL wrong: nothing wrong with the batch, keep it and back off
            status == 401 || status == 403 || status == 404 -> {
                SurfMetrics.logPushFailed()
                warnLimited(
                    "Loki refused the push (HTTP $status): check the Loki URL, user and password; " +
                            "the lines are kept and pushed again"
                )
                false
            }

            else -> {
                SurfMetrics.logPushFailed()
                SurfMetrics.logLinesDropped(batch.size)
                warnLimited("Loki rejected ${batch.size} log lines (HTTP $status), they are dropped")
                true
            }
        }
    }

    /** [batch] with personal data removed ([LogPrivacy.logLine]) unless [LokiOptions.redact] is off. */
    private fun redacted(batch: List<LogLine>): List<LogLine> {
        val current = options
        if (!current.redact) return batch
        return batch.map { line ->
            val message = LogPrivacy.logLine(line.message, current.privateCommands)
            if (message == line.message) line
            else LogLine(line.epochNanos, line.level, line.logger, line.thread, message, line.thrown, line.player, line.context, line.plugin)
        }
    }

    /** Logs [message] at most once per [WARNING_INTERVAL_MILLIS], with the number of warnings left out since. */
    private fun warnLimited(message: String) {
        val now = System.currentTimeMillis()
        if (lastWarningMillis != 0L && now - lastWarningMillis < WARNING_INTERVAL_MILLIS) {
            suppressedWarnings++
            return
        }
        val suppressed = suppressedWarnings
        lastWarningMillis = now
        suppressedWarnings = 0
        log.warning(if (suppressed > 0) "$message ($suppressed similar warnings left out)" else message)
    }

    /** Stops the thread and tries to push what is left once (at most [LokiOptions.batchSize] × 4 lines). */
    fun stop() {
        if (!running) return
        running = false
        thread?.interrupt()
        runCatching { thread?.join(2_000) }
        thread = null
        repeat(4) {
            val batch = synchronized(lock) { take() }
            if (batch.isEmpty() || !send(batch)) return
        }
    }

    /** Clears the buffer without sending (monitoring switched off). */
    fun clear() = synchronized(lock) { buffer.clear() }

    companion object {
        // java.util.logging and ignored by the appender, so a Loki problem cannot feed itself.
        const val LOGGER_NAME = "surf-monitoring"
        internal val log: Logger = Logger.getLogger(LOGGER_NAME)

        private const val WARNING_INTERVAL_MILLIS = 60_000L

        /** The real transport: an HTTP POST with gzip and optional basic auth. */
        fun http(url: String, user: String?, password: String?): Transport {
            val client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build()
            val authorization = user?.let {
                "Basic " + Base64.getEncoder().encodeToString("$it:${password.orEmpty()}".toByteArray(Charsets.UTF_8))
            }
            val uri = URI(url)
            return Transport { body ->
                val request = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json")
                    .header("Content-Encoding", "gzip")
                    .apply { authorization?.let { header("Authorization", it) } }
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                    .build()
                client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode()
            }
        }
    }
}

/** Tunables of log shipping (config store section `monitoring`). */
data class LokiOptions(
    val batchSize: Int = 500,
    val flushMillis: Long = 1_000,
    val bufferSize: Int = 10_000,
    val minimumLevel: String = "INFO",
    /** Loggers (names or name prefixes ending in `.`) whose lines are never shipped. */
    val excludedLoggers: Set<String> = emptySet(),
    /** Whether IP addresses and the arguments of [privateCommands] are removed ([LogPrivacy]). */
    val redact: Boolean = true,
    /** Commands whose arguments are not shipped, see [LogPrivacy.DEFAULT_PRIVATE_COMMANDS]. */
    val privateCommands: Set<String> = LogPrivacy.DEFAULT_PRIVATE_COMMANDS,
) {
    fun sanitized() = LokiOptions(
        batchSize = batchSize.coerceIn(1, 10_000),
        flushMillis = flushMillis.coerceIn(100, 60_000),
        bufferSize = bufferSize.coerceIn(100, 1_000_000),
        minimumLevel = minimumLevel.uppercase(Locale.ROOT),
        excludedLoggers = excludedLoggers.map { it.trim() }.filter { it.isNotEmpty() }.toSet(),
        redact = redact,
        privateCommands = privateCommands.map { it.trim().removePrefix("/").lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }.toSet(),
    )

    /** Whether lines of [logger] are left out ([excludedLoggers]). */
    fun excludes(logger: String): Boolean =
        excludedLoggers.any { if (it.endsWith(".")) logger.startsWith(it) else logger == it }
}
