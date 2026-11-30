package dev.slne.surf.core.core.client.friends.util

import kotlin.math.ceil
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.DurationUnit

/**
 * Rounds up to whole minutes, but to at least one minute, so a wait that is not over yet never
 * reads as nothing.
 */
fun Duration.roundUpToMinutes(): Duration =
    ceil(toDouble(DurationUnit.MINUTES)).toLong().coerceAtLeast(1).minutes
