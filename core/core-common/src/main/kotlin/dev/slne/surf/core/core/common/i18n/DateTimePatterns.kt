package dev.slne.surf.core.core.common.i18n

import java.time.DateTimeException
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.*

/**
 * Translation keys whose text is a [DateTimeFormatter] pattern, not a message. They are edited
 * like every text (`/surfcore i18n set`), so a pattern is checked before it is stored, and a
 * broken one falls back to [FALLBACK] instead of failing every caller.
 */
object DateTimePatterns {
    /** The pattern of `formatDateTime` (`dd.MM.yyyy HH:mm` in German). */
    const val DATE_TIME_KEY = "common.time.date-time-pattern"

    /** The keys holding a pattern. */
    val KEYS: Set<String> = setOf(DATE_TIME_KEY)

    /** Used when the stored pattern is unusable. */
    const val FALLBACK = "dd.MM.yyyy HH:mm"

    private val sample = OffsetDateTime.of(2024, 12, 31, 23, 59, 0, 0, ZoneOffset.UTC)

    /** Why [pattern] cannot format an `OffsetDateTime`, or `null` when it can. */
    fun problem(pattern: String): String? = try {
        DateTimeFormatter.ofPattern(pattern).format(sample)
        null
    } catch (e: IllegalArgumentException) {
        e.message ?: e.toString()
    } catch (e: DateTimeException) {
        e.message ?: e.toString()
    }

    /**
     * The formatter of [pattern] in [language] (month and day names in that language), or the one
     * of [FALLBACK] when [pattern] is unusable ([problem]).
     */
    fun formatter(pattern: String, language: String): DateTimeFormatter {
        val locale = Locale.forLanguageTag(language)
        val usable = if (problem(pattern) == null) pattern else FALLBACK
        return DateTimeFormatter.ofPattern(usable, locale)
    }
}
