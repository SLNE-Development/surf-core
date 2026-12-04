package dev.slne.surf.core.core.common.playtime.payout

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class PlaytimePayoutsTest {
    private val hour = PlaytimePayouts.intervalSeconds(60)

    @Test
    fun `intervals below a minute count as a minute`() {
        assertEquals(60, PlaytimePayouts.intervalSeconds(0))
        assertEquals(3600, hour)
    }

    @Test
    fun `nothing is due before the next boundary`() {
        assertNull(PlaytimePayouts.dueBoundary(playtimeSeconds = 3599, markSeconds = 0, intervalSeconds = hour))
    }

    @Test
    fun `the boundary is due once reached and stays due until claimed`() {
        assertEquals(3600L, PlaytimePayouts.dueBoundary(3600, 0, hour))
        assertEquals(3600L, PlaytimePayouts.dueBoundary(3601, 0, hour))
    }

    @Test
    fun `missed intervals are not paid in a row, only the latest boundary`() {
        assertEquals(3 * 3600L, PlaytimePayouts.dueBoundary(3 * 3600 + 5, 0, hour))
    }

    @Test
    fun `rejoining just before a paid boundary does not pay it again`() {
        // Paid at 2 h; the < 1 minute session that reached it was not stored, so the next join
        // starts the counter at the stored 2 h - 30 s again.
        val mark = 2 * 3600L
        val rejoinedAt = 2 * 3600L - 30

        for (playtime in rejoinedAt..rejoinedAt + 60) {
            assertNull(PlaytimePayouts.dueBoundary(playtime, mark, hour), "paid again at $playtime")
        }
        assertEquals(3 * 3600L, PlaytimePayouts.dueBoundary(3 * 3600, mark, hour))
    }

    @Test
    fun `a counter loaded exactly on an unpaid boundary is still paid`() {
        assertEquals(3600L, PlaytimePayouts.dueBoundary(3600, PlaytimePayouts.initialMark(3599, hour), hour))
    }

    @Test
    fun `the initial mark pays nothing retroactively`() {
        val stored = 5 * 3600L + 1200
        val mark = PlaytimePayouts.initialMark(stored, hour)

        assertEquals(5 * 3600L, mark)
        assertNull(PlaytimePayouts.dueBoundary(stored, mark, hour))
        assertEquals(6 * 3600L, PlaytimePayouts.dueBoundary(6 * 3600, mark, hour))
    }

    @Test
    fun `a changed interval keeps the mark meaningful`() {
        // paid up to 2 h with an hourly interval, now every 30 minutes
        assertNull(PlaytimePayouts.dueBoundary(2 * 3600 + 60, 2 * 3600, 1800))
        assertEquals(2 * 3600L + 1800, PlaytimePayouts.dueBoundary(2 * 3600 + 1800, 2 * 3600, 1800))
    }
}
