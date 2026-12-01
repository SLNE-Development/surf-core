package dev.slne.surf.core.core.common.monitoring.loki

/**
 * One log line waiting to be pushed to Loki. Built on the logging thread with as little work as
 * possible: the stack trace is rendered and the error code looked up on the shipping thread.
 *
 * @property epochNanos the time of the event in nanoseconds since the epoch
 * @property level Log4j2's level name (`INFO`, `WARN`, …)
 * @property player the uuid of the player the line is about, if one of its parameters was a player
 */
class LogLine(
    val epochNanos: Long,
    val level: String,
    val logger: String,
    val thread: String,
    val message: String,
    val thrown: Throwable? = null,
    val player: String? = null,
)

/** What the error reporter knows about a throwable: its code and the plugin it blamed. */
data class LogErrorInfo(val code: String?, val plugin: String?)
