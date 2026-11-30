package dev.slne.surf.core.paper.essentials.util.time

/*
 * Pure world clock math of the vanilla 26.3 `/time` command.
 */

/**
 * The total ticks a clock moves to when set to a time marker at [markerTicks]
 * (vanilla `ClockTimeMarker.resolveTimeToMoveTo`): the next occurrence strictly after
 * [totalTicks] for a periodic marker, the marker itself otherwise.
 */
fun resolveTimeMarkerTarget(totalTicks: Long, markerTicks: Long, periodTicks: Int?): Long {
    if (periodTicks == null) return markerTicks
    val duration = markerTicks - totalTicks % periodTicks
    return totalTicks + if (duration > 0L) duration else periodTicks + duration
}

/** The position within a timeline (vanilla `Timeline.getCurrentTicks`). */
fun timelineCurrentTicks(totalTicks: Long, periodTicks: Int?): Long =
    if (periodTicks == null) totalTicks else totalTicks % periodTicks

/** How often a timeline has repeated (vanilla `Timeline.getPeriodCount`). */
fun timelineRepetitions(totalTicks: Long, periodTicks: Int?): Long =
    if (periodTicks == null) 0L else totalTicks / periodTicks

/** A clock total after adding [ticks], never below zero (vanilla `ServerClockManager.addTicks`). */
fun addClockTicks(totalTicks: Long, ticks: Long): Long = maxOf(totalTicks + ticks, 0L)

private val TIME_PATTERN = Regex("""^([+-]?(?:\d+\.?\d*|\.\d+))([dst]?)$""")

/**
 * Parses a `minecraft:time` value that may be negative: a number with an optional unit
 * `d` (days, 24000 ticks), `s` (seconds, 20 ticks) or `t` (ticks, the default), rounded like
 * vanilla's `TimeArgument` (`Math.round(number * unit)`). `null` if [input] is no such value.
 */
fun parseSignedTimeTicks(input: String): Int? {
    val match = TIME_PATTERN.matchEntire(input) ?: return null
    val number = match.groupValues[1].toFloatOrNull() ?: return null
    val unit = when (match.groupValues[2]) {
        "d" -> 24_000
        "s" -> 20
        else -> 1
    }
    val ticks = number * unit
    if (!ticks.isFinite()) return null
    return Math.round(ticks)
}
