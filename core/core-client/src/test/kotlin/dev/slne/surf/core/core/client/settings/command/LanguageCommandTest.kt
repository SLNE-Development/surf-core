package dev.slne.surf.core.core.client.settings.command

import dev.slne.surf.core.api.settings.setting.LanguageOverride
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class LanguageCommandTest {
    @Test
    fun `every literal selects its language`() {
        assertEquals(LanguageOverride.DE, LanguageOverride.byDisplayName("deutsch"))
        assertEquals(LanguageOverride.EN, LanguageOverride.byDisplayName("english"))
        assertEquals(LanguageOverride.AUTO, LanguageOverride.byDisplayName("auto"))
    }

    @Test
    fun `parsing ignores case`() {
        assertEquals(LanguageOverride.EN, LanguageOverride.byDisplayName("English"))
    }

    @Test
    fun `an unknown literal selects nothing`() {
        assertNull(LanguageOverride.byDisplayName("francais"))
    }

    @Test
    fun `every language can be selected`() {
        assertEquals(
            LanguageOverride.entries.toSet(),
            LanguageCommand.LITERALS.map { LanguageOverride.byDisplayName(it) }.toSet(),
        )
    }
}
