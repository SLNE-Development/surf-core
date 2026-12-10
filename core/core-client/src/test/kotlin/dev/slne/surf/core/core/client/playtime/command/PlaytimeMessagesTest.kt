package dev.slne.surf.core.core.client.playtime.command

import dev.slne.surf.api.core.messages.adventure.plain
import dev.slne.surf.core.api.playtime.session.PlaytimeSession
import dev.slne.surf.core.core.client.i18n.TestTranslations
import dev.slne.surf.core.core.client.playtime.streak.LoginStreak
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class PlaytimeMessagesTest {
    private val start: LocalDateTime = LocalDateTime.of(2026, 1, 1, 12, 0)

    private val sessions = listOf(
        PlaytimeSession(
            playerUuid = UUID.randomUUID(),
            sessionId = UUID.randomUUID(),
            server = "survival-1",
            category = "survival",
            startTime = start,
            endTime = start.plusSeconds(3661)
        )
    )

    @BeforeEach
    fun loadTexts() = TestTranslations.load()

    private fun overviewLines(language: String, streak: LoginStreak?, targetName: String? = null) =
        playtimeOverview(language, sessions, streak, targetName).plain().lines()

    @Test
    fun `the own overview reads as before in German`() {
        val lines = overviewLines("de", LoginStreak(3, 7))

        assertTrue(lines.any { it.endsWith("Deine Spielzeit") }, lines.toString())
        assertTrue(lines.any { it.endsWith("Gesamt: 1h 01m 01s") }, lines.toString())
        assertTrue(lines.any { it.endsWith("Login-Streak: 3 Tage (Best: 7 Tage)") }, lines.toString())
        assertTrue(lines.any { it.endsWith("- survival: 1h 01m 01s") }, lines.toString())
        assertTrue(lines.any { it.endsWith("    survival-1: 1h 01m 01s") }, lines.toString())
    }

    @Test
    fun `the overview of another player in English`() {
        val lines = overviewLines("en", LoginStreak(1, 2), targetName = "NotAmmo")

        assertTrue(lines.any { it.endsWith("Playtime of NotAmmo") }, lines.toString())
        assertTrue(lines.any { it.endsWith("Total: 1h 01m 01s") }, lines.toString())
        assertTrue(lines.any { it.endsWith("Login streak: 1 day (best: 2 days)") }, lines.toString())
    }

    @Test
    fun `servers are stored by name and shown by display name (SPV-04)`() {
        val lines = playtimeOverview("en", sessions, null, serverDisplayName = { if (it == "survival-1") "Survival" else it })
            .plain().lines()

        assertTrue(lines.any { it.endsWith("    Survival: 1h 01m 01s") }, lines.toString())
    }

    @Test
    fun `no streak is shown as such`() {
        assertTrue(overviewLines("de", null).any { it.endsWith("Login-Streak: Keine Streak (Best: 0 Tage)") })
        assertTrue(overviewLines("en", LoginStreak(0, 4)).any { it.endsWith("Login streak: No streak (best: 4 days)") })
    }

    @Test
    fun `pause dates are written per language`() {
        val date = LocalDate.of(2026, 12, 31)

        assertEquals("31.12.2026", date.formatPauseDate("de"))
        assertEquals("2026-12-31", date.formatPauseDate("en"))
    }
}
