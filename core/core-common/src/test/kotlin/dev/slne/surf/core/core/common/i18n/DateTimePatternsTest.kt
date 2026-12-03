package dev.slne.surf.core.core.common.i18n

import dev.slne.surf.core.i18n.DefaultTranslations
import java.time.OffsetDateTime
import java.time.ZoneOffset
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class DateTimePatternsTest {
    private val moment = OffsetDateTime.of(2025, 3, 4, 5, 6, 0, 0, ZoneOffset.UTC)

    @Test
    fun `the shipped patterns are usable`() {
        val defaults = DefaultTranslations.load(javaClass.classLoader)
        for ((language, texts) in defaults) for (key in DateTimePatterns.KEYS) {
            val pattern = texts[key] ?: continue
            assertNull(DateTimePatterns.problem(pattern), "$language $key: $pattern")
        }
    }

    @Test
    fun `broken patterns are reported`() {
        assertNotNull(DateTimePatterns.problem("dd.MM.yyyy HH:mm Uhr"), "unquoted letters")
        assertNotNull(DateTimePatterns.problem("yyyy-MM-dd VV"), "needs a zone id")
        assertNull(DateTimePatterns.problem("dd.MM.yyyy HH:mm 'Uhr'"))
    }

    @Test
    fun `a broken pattern falls back, names follow the language`() {
        assertEquals("04.03.2025 05:06", moment.format(DateTimePatterns.formatter("bbb nonsense", "de")))
        assertEquals("März", moment.format(DateTimePatterns.formatter("MMMM", "de")))
        assertEquals("March", moment.format(DateTimePatterns.formatter("MMMM", "en")))
    }
}
