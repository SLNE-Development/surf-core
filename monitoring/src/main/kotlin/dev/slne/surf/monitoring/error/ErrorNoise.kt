package dev.slne.surf.monitoring.error

import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.nio.channels.ClosedChannelException
import java.util.concurrent.CancellationException
import java.util.concurrent.RejectedExecutionException

/**
 * Errors that are expected while a server, RabbitMQ or Redis restarts and say nothing about a bug:
 * they are counted and stay in the server log, but are not sent to GlitchTip
 * (docs/error-reporting.md, "What is not sent").
 *
 * Deliberately narrow. A lost connection is noise only where the infrastructure itself reports it
 * (the driver's reconnect loop, the proxy's connection to a backend). As soon as a plugin's own
 * code is on the stack, a plugin fails to start, or a player, command or RPC call is affected, the
 * lost connection broke something and the error is sent.
 */
internal object ErrorNoise {
    /** Where a lost connection is only background chatter; every other capture has a victim. */
    private val BACKGROUND = setOf(Capture.LOG, Capture.TASK)

    /** A command, kicked player or RPC call is always reported, whatever the cause. */
    private val ALWAYS_SENT = setOf(Capture.COMMAND, Capture.CONNECTION, Capture.RPC)

    private val LOST_CONNECTION = Regex(
        "connection reset|connection refused|connection timed out|broken pipe|no route to host|" +
            "(host|network) is unreachable",
        RegexOption.IGNORE_CASE,
    )
    private val STARTUP = Regex("while (enabling|loading|initiali[sz]ing)|could not load", RegexOption.IGNORE_CASE)
    private val CLOSED_PLUGIN_DISPATCHER = Regex("""MCCoroutine-.+ is closed""")
    private const val DISABLED_PLUGIN_COROUTINE = "attempted to start a new coroutine session while being disabled"
    private const val REDISSON_PING_TIMEOUT = "Command execution timeout for command: (PING)"

    fun isNoise(
        throwable: Throwable,
        capture: Capture,
        details: ErrorDetails,
        ownerOf: (String) -> String?,
        isFramework: (String) -> Boolean,
        featureOf: (String) -> String?,
    ): Boolean {
        if (capture in ALWAYS_SENT) return false
        val chain = ErrorAttribution.chainOf(throwable)
        if (isShutdown(throwable, chain)) return true

        if (capture !in BACKGROUND || !isLostConnection(chain.last())) return false
        if (details.message?.let(STARTUP::containsMatchIn) == true) return false
        return !involvesPluginCode(chain, details, ownerOf, isFramework, featureOf)
    }

    /** Coroutines that outlive their plugin while the server stops. */
    private fun isShutdown(throwable: Throwable, chain: List<Throwable>): Boolean {
        // By name: TimeoutCancellationException is a CancellationException too, but a real failure.
        if (throwable is CancellationException &&
            throwable.javaClass.simpleName in setOf("CancellationException", "JobCancellationException")
        ) {
            return true
        }
        return chain.any { error ->
            val message = error.message.orEmpty()
            (error is RejectedExecutionException && CLOSED_PLUGIN_DISPATCHER.containsMatchIn(message)) ||
                DISABLED_PLUGIN_COROUTINE in message
        }
    }

    /**
     * Whether [root], the deepest cause, is a lost or refused connection. Netty, Lettuce and
     * Redisson are shaded and relocated by every plugin, so their types are matched by name.
     */
    private fun isLostConnection(root: Throwable): Boolean {
        // Netty throws NoRouteToHostException without a message, so the text below would miss it.
        if (root is ConnectException || root is NoRouteToHostException || root is ClosedChannelException) return true
        val message = root.message.orEmpty()
        return when (root.javaClass.name.substringAfterLast('.').substringAfterLast('$')) {
            "ReadTimeoutException", "RedisCommandTimeoutException" -> true
            // Only the keep-alive: other command timeouts can be a slow command or a small pool.
            "RedisTimeoutException" -> message.startsWith(REDISSON_PING_TIMEOUT)
            // SocketException and Netty's NativeIoException too; a BindException does not match.
            else -> root is IOException && LOST_CONNECTION.containsMatchIn(message)
        }
    }

    private fun involvesPluginCode(
        chain: List<Throwable>,
        details: ErrorDetails,
        ownerOf: (String) -> String?,
        isFramework: (String) -> Boolean,
        featureOf: (String) -> String?,
    ): Boolean {
        fun isInfrastructure(plugin: String) = isFramework(plugin) || isProxy(plugin)

        val named = listOfNotNull(details.plugin, details.tags["plugin.reported"])
        if (details.feature != null || named.any { !isInfrastructure(it) }) return true
        return chain.asSequence().flatMap { it.stackTrace.asSequence() }.map { it.className }.distinct().any { type ->
            runCatching { featureOf(type) }.getOrNull() != null ||
                runCatching { ownerOf(type) }.getOrNull()?.let { !isInfrastructure(it) } == true
        }
    }

    /** Velocity-CTD registers itself as a plugin; its own Redis heartbeat is server code. */
    private fun isProxy(plugin: String): Boolean = plugin.replace("-", "").equals("velocityctd", ignoreCase = true)
}
