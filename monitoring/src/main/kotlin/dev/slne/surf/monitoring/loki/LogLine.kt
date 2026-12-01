package dev.slne.surf.monitoring.loki

/**
 * One log line waiting to be pushed to Loki. Built on the logging thread with as little work as
 * possible: the stack trace is rendered, the plugin resolved and the error code looked up on the
 * shipping thread.
 *
 * @property epochNanos the time of the event in nanoseconds since the epoch
 * @property level Log4j2's level name (`INFO`, `WARN`, …)
 * @property player the uuid of the player the line is about, if one of its parameters was a player
 * @property context the Log4j2 ThreadContext (MDC) of the event, or the fields of a monitoring
 *   event; becomes structured metadata
 * @property plugin the plugin the line belongs to, when the caller knows it (events of the public
 *   API); otherwise resolved from the logger name
 */
class LogLine(
    val epochNanos: Long,
    val level: String,
    val logger: String,
    val thread: String,
    val message: String,
    val thrown: Throwable? = null,
    val player: String? = null,
    val context: Map<String, String> = emptyMap(),
    val plugin: String? = null,
)

/** What the error reporter knows about a throwable: its code and the plugin it blamed. */
data class LogErrorInfo(val code: String?, val plugin: String?)
