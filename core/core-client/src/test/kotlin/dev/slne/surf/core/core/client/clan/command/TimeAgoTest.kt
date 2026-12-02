package dev.slne.surf.core.core.client.clan.command

import dev.slne.surf.api.core.messages.adventure.plain
import dev.slne.surf.core.core.client.i18n.TestTranslations
import java.time.OffsetDateTime
import java.time.ZoneOffset
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class TimeAgoTest {
    private val now: OffsetDateTime = OffsetDateTime.of(2026, 2, 10, 19, 30, 0, 0, ZoneOffset.UTC)

    @BeforeEach
    fun loadTexts() = TestTranslations.load()

    private fun ago(seconds: Long, language: String = "de") =
        formatTimeAgo(now.minusSeconds(seconds), now, language).plain()

    @Test
    fun `renders anything below a minute as just now`() {
        assertEquals("Gerade eben", ago(0))
        assertEquals("Gerade eben", ago(59))
        assertEquals("Just now", ago(59, "en"))
    }

    @Test
    fun `renders minutes until the first full hour`() {
        assertEquals("Vor 1 Minute", ago(60))
        assertEquals("Vor 2 Minuten", ago(120))
        assertEquals("Vor 59 Minuten", ago(59 * 60))
        assertEquals("1 minute ago", ago(60, "en"))
    }

    @Test
    fun `renders hours until the first full day`() {
        assertEquals("Vor 1 Stunde", ago(3600))
        assertEquals("Vor 3 Stunden", ago(3 * 3600))
        assertEquals("Vor 23 Stunden", ago(23 * 3600))
        assertEquals("3 hours ago", ago(3 * 3600, "en"))
    }

    @Test
    fun `renders days once a full day has passed`() {
        assertEquals("Vor 1 Tag", ago(24 * 3600))
        assertEquals("Vor 12 Tagen", ago(12 * 24 * 3600))
        assertEquals("12 days ago", ago(12 * 24 * 3600, "en"))
    }

    @Test
    fun `renders a timestamp from the future as just now`() {
        assertEquals("Gerade eben", formatTimeAgo(now.plusHours(5), now, "de").plain())
    }
}
