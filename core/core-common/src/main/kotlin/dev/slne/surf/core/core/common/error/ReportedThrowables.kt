package dev.slne.surf.core.core.common.error

import java.util.*

/**
 * The throwables already reported, with their code, so the same failure is not sent twice when it
 * passes several capture hooks: a surf-core wrapper reports it and logs it, the log appender sees
 * the log line; Paper wraps a listener failure in an `EventException` whose cause was reported.
 * The plugin the report blamed is kept too, for the log lines shipped to Loki (`plugin`,
 * `error_code`).
 *
 * Weak keys: holding a throwable holds its stack and whatever it references.
 */
internal class ReportedThrowables {
    class Entry(val code: String, @Volatile var plugin: String? = null)

    // Throwable does not override equals/hashCode, so this is identity based.
    private val reported = WeakHashMap<Throwable, Entry>()

    /** The code [throwable] or one of its causes was reported with, if any. */
    fun codeOf(throwable: Throwable): String? = entryOf(throwable)?.code

    /** The entry of [throwable] or of one of its causes, if any. */
    fun entryOf(throwable: Throwable): Entry? = synchronized(reported) {
        ErrorAttribution.chainOf(throwable).firstNotNullOfOrNull { reported[it] }
    }

    fun remember(throwable: Throwable, code: String) {
        synchronized(reported) { reported[throwable] = Entry(code) }
    }

    fun rememberPlugin(throwable: Throwable, plugin: String) {
        synchronized(reported) { reported[throwable]?.plugin = plugin }
    }
}
