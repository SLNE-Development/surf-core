package dev.slne.surf.core.core.client.friends.util

import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.ceil
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.DurationUnit

private val DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")

/**
 * This moment in German notation, for texts not translated yet (the profile menu). Translated
 * texts use `formatDateTime(language)` of the i18n package.
 */
fun OffsetDateTime.format(): String = format(DATE_TIME_FORMATTER)

/**
 * Rounds up to whole minutes, but to at least one minute, so a wait that is not over yet never
 * reads as nothing.
 */
fun Duration.roundUpToMinutes(): Duration =
    ceil(toDouble(DurationUnit.MINUTES)).toLong().coerceAtLeast(1).minutes
