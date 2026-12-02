package dev.slne.surf.core.i18n

import java.util.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class LanguagesTest {
    @Test
    fun `every German client locale is German`() {
        for (tag in listOf("de-DE", "de-AT", "de-CH", "de")) {
            assertEquals("de", Languages.ofLocale(Locale.forLanguageTag(tag)), tag)
        }
    }

    @Test
    fun `every other client locale is English`() {
        for (tag in listOf("en-US", "en-GB", "fr-FR", "pl-PL", "nl-NL")) {
            assertEquals("en", Languages.ofLocale(Locale.forLanguageTag(tag)), tag)
        }
    }

    @Test
    fun `no locale falls back to German`() {
        assertEquals("de", Languages.ofLocale(null))
    }

    @Test
    fun `supported languages ignore case`() {
        assertEquals("en", Languages.supported(" EN "))
        assertNull(Languages.supported("fr"))
    }
}
