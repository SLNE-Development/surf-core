package dev.slne.surf.core.core.common.error

import java.util.*

/**
 * The throwables already reported, with their code, so the same failure is not sent twice when it
 * passes several capture hooks: a surf-core wrapper reports it and logs it, the log appender sees
 * the log line; Paper wraps a listener failure in an `EventException` whose cause was reported.
 *
 * Weak keys: holding a throwable holds its stack and whatever it references.
 */
internal class ReportedThrowables {
    // Throwable does not override equals/hashCode, so this is identity based.
    private val reported = WeakHashMap<Throwable, String>()

    /** The code [throwable] or one of its causes was reported with, if any. */
    fun codeOf(throwable: Throwable): String? = synchronized(reported) {
        ErrorAttribution.chainOf(throwable).firstNotNullOfOrNull { reported[it] }
    }

    fun remember(throwable: Throwable, code: String) {
        synchronized(reported) { reported[throwable] = code }
    }
}
