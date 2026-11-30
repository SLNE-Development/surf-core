package dev.slne.surf.core.core.common.error

import java.util.*

/**
 * How an error reached the reporter; becomes the `capture` tag of the event.
 */
enum class Capture(val id: String, val handled: Boolean) {
    /** A surf-core command executor (the sender got the code), or a command failure in the log. */
    COMMAND("command", true),

    /** An event listener. */
    LISTENER("listener", true),

    /** A scheduled task. */
    TASK("task", true),

    /** A coroutine of a surf-core scope or of a plugin's mccoroutine scope. */
    COROUTINE("coroutine", false),

    /** A server-side RPC handler (microservice). */
    RPC("rpc", true),

    /** One of surf-core's connection failures; the player was kicked with the code. */
    CONNECTION("connection", true),

    /** Something logged at ERROR or above with a throwable (any plugin, the server itself). */
    LOG("log", true),

    /**
     * The server's central exception handler (Minestom's `ExceptionManager`: event listeners,
     * scheduler tasks, packet handling of every plugin).
     */
    SERVER("server", true),

    /** A thread died of an exception nobody caught. */
    UNCAUGHT("uncaught", false),
}

/** A player involved in an error. */
data class ErrorPlayer(val uuid: UUID, val name: String?)

/**
 * What the place that caught an error knows about it beyond the throwable.
 *
 * @property feature the surf-core feature, if known better than the stack tells
 * @property plugin the causing plugin, if known better than the stack tells (e.g. mccoroutine's
 * exception event names the plugin whose scope failed)
 * @property message a human readable description (the log line, the staff message of a connection
 * failure, the command line)
 * @property logger the logger that reported it, for log captures
 * @property thread the thread the error happened on, if not the current one
 * @property tags further tags (`command`, `event`, `rpc.service`, …)
 */
data class ErrorDetails(
    val feature: String? = null,
    val plugin: String? = null,
    val player: ErrorPlayer? = null,
    val message: String? = null,
    val logger: String? = null,
    val thread: String? = null,
    val tags: Map<String, String> = emptyMap(),
)
