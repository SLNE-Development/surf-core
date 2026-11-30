package dev.slne.surf.core.paper.essentials.util.time

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ClockMathTest {
    @Test
    fun `moving to a marker later today stays on the same day`() {
        assertEquals(24_000L * 3 + 6_000, resolveTimeMarkerTarget(24_000L * 3 + 1_000, 6_000, 24_000))
    }

    @Test
    fun `moving to a marker that has passed goes to the next day`() {
        assertEquals(24_000L * 4 + 1_000, resolveTimeMarkerTarget(24_000L * 3 + 13_000, 1_000, 24_000))
    }

    @Test
    fun `moving to the current marker moves a full period`() {
        assertEquals(24_000L + 1_000, resolveTimeMarkerTarget(1_000, 1_000, 24_000))
    }

    @Test
    fun `a marker without a period is absolute`() {
        assertEquals(500L, resolveTimeMarkerTarget(90_000, 500, null))
    }

    @Test
    fun `named times resolve with the overworld period`() {
        assertEquals(13_000L, NamedTime.NIGHT.resolveTarget(12_000))
        assertEquals(24_000L, NamedTime.WAKE_UP_FROM_SLEEP.resolveTarget(18_000))
        assertEquals(NamedTime.DAY, NamedTime.byKey("day"))
        assertEquals(NamedTime.MIDNIGHT, NamedTime.byKey("minecraft:midnight"))
        assertNull(NamedTime.byKey("other:day"))
    }

    @Test
    fun `timeline ticks and repetitions`() {
        assertEquals(1_500L, timelineCurrentTicks(49_500, 24_000))
        assertEquals(2L, timelineRepetitions(49_500, 24_000))
        assertEquals(49_500L, timelineCurrentTicks(49_500, null))
        assertEquals(0L, timelineRepetitions(49_500, null))
    }

    @Test
    fun `adding never goes below zero`() {
        assertEquals(0L, addClockTicks(100, -500))
        assertEquals(600L, addClockTicks(100, 500))
    }

    @Test
    fun `signed times parse with units`() {
        assertEquals(100, parseSignedTimeTicks("100"))
        assertEquals(-100, parseSignedTimeTicks("-100"))
        assertEquals(-100, parseSignedTimeTicks("-100t"))
        assertEquals(-100, parseSignedTimeTicks("-5s"))
        assertEquals(12_000, parseSignedTimeTicks("0.5d"))
        assertEquals(-24_000, parseSignedTimeTicks("-1d"))
        assertEquals(2, parseSignedTimeTicks("1.5"))
        assertEquals(10, parseSignedTimeTicks(".5s"))
    }

    @Test
    fun `invalid signed times are rejected`() {
        assertNull(parseSignedTimeTicks(""))
        assertNull(parseSignedTimeTicks("d"))
        assertNull(parseSignedTimeTicks("5x"))
        assertNull(parseSignedTimeTicks("--5"))
        assertNull(parseSignedTimeTicks("5 d"))
    }
}
