package dev.slne.surf.core.microservice.playtime.streak

import java.time.LocalDate
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LoginStreaksTest {
    private fun day(value: String): LocalDate = LocalDate.parse(value)
    private fun days(vararg values: String): Set<LocalDate> = values.mapTo(HashSet(), ::day)
    private fun pause(start: String, end: String) = day(start)..day(end)

    private val today = day("2026-12-10")

    @Test
    fun `count goes backwards from the given day and stops at a gap`() {
        val logins = days("2026-12-05", "2026-12-07", "2026-12-08", "2026-12-09")

        assertEquals(3, LoginStreaks.count(logins, emptyList(), day("2026-12-09")))
        assertEquals(0, LoginStreaks.count(logins, emptyList(), today))
    }

    @Test
    fun `paused days neither break nor count`() {
        val logins = days("2026-12-05", "2026-12-08", "2026-12-09")

        assertEquals(3, LoginStreaks.count(logins, listOf(pause("2026-12-06", "2026-12-07")), day("2026-12-09")))
    }

    @Test
    fun `advance keeps the streak on the same day`() {
        assertEquals(StreakState(4, today), LoginStreaks.advance(StreakState(4, today), today, emptyList()))
    }

    @Test
    fun `advance extends the streak the day after the last login`() {
        assertEquals(StreakState(5, today), LoginStreaks.advance(StreakState(4, day("2026-12-09")), today, emptyList()))
    }

    @Test
    fun `advance extends the streak across a paused gap`() {
        val pauses = listOf(pause("2026-12-07", "2026-12-09"))

        assertEquals(StreakState(5, today), LoginStreaks.advance(StreakState(4, day("2026-12-06")), today, pauses))
    }

    @Test
    fun `advance resets the streak after a missed day`() {
        assertEquals(StreakState(1, today), LoginStreaks.advance(StreakState(4, day("2026-12-08")), today, emptyList()))
    }

    @Test
    fun `advance leaves the streak unchanged for a day before the last login`() {
        val stored = StreakState(4, day("2026-12-11"))

        assertEquals(stored, LoginStreaks.advance(stored, today, emptyList()))
        // also with a pause somewhere, which used to count as a bridged gap
        assertEquals(stored, LoginStreaks.advance(stored, today, listOf(pause("2026-01-01", "2026-01-02"))))
    }

    @Test
    fun `the first login without a stored streak keeps the streak of the sessions`() {
        val logins = days("2026-12-07", "2026-12-08", "2026-12-09")

        assertEquals(StreakState(4, today), LoginStreaks.firstLogin(logins, emptyList(), today))
    }

    @Test
    fun `the first login counts a session stored today only once`() {
        val logins = days("2026-12-08", "2026-12-09", "2026-12-10")

        assertEquals(StreakState(3, today), LoginStreaks.firstLogin(logins, emptyList(), today))
    }

    @Test
    fun `the first login after a gap or without sessions starts at one`() {
        assertEquals(StreakState(1, today), LoginStreaks.firstLogin(days("2026-12-01"), emptyList(), today))
        assertEquals(StreakState(1, today), LoginStreaks.firstLogin(emptySet(), emptyList(), today))
    }

    @Test
    fun `the shown streak is zero once it expired`() {
        assertEquals(4, LoginStreaks.currentOn(StreakState(4, today), today, emptyList()))
        assertEquals(4, LoginStreaks.currentOn(StreakState(4, day("2026-12-09")), today, emptyList()))
        assertEquals(0, LoginStreaks.currentOn(StreakState(4, day("2026-12-08")), today, emptyList()))
        assertEquals(
            4,
            LoginStreaks.currentOn(StreakState(4, day("2026-12-08")), today, listOf(pause("2026-12-09", "2026-12-09")))
        )
        assertEquals(0, LoginStreaks.currentOn(StreakState(0, null), today, emptyList()))
    }

    @Test
    fun `a streak is running until the day after the last login`() {
        assertTrue(LoginStreaks.isRunning(day("2026-12-09"), today, emptyList()))
        assertFalse(LoginStreaks.isRunning(day("2026-12-08"), today, emptyList()))
    }

    @Test
    fun `the playtime zone defaults to Europe Berlin`() {
        assertEquals(ZoneId.of("Europe/Berlin"), PlaytimeClock.parseZone(null))
        assertEquals(ZoneId.of("Europe/Berlin"), PlaytimeClock.parseZone(" "))
        assertEquals(ZoneId.of("UTC"), PlaytimeClock.parseZone("UTC"))
    }
}
