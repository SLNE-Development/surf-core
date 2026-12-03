package dev.slne.surf.core.core.client.settings.command

import dev.slne.surf.core.api.settings.setting.LanguageOverride
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class LanguageCommandTest {
    @Test
    fun `every literal selects its language`() {
        assertEquals(LanguageOverride.DE, LanguageCommand.parse("deutsch"))
        assertEquals(LanguageOverride.EN, LanguageCommand.parse("english"))
        assertEquals(LanguageOverride.AUTO, LanguageCommand.parse("auto"))
    }

    @Test
    fun `parsing ignores case`() {
        assertEquals(LanguageOverride.EN, LanguageCommand.parse("English"))
    }

    @Test
    fun `an unknown literal selects nothing`() {
        assertNull(LanguageCommand.parse("francais"))
    }

    @Test
    fun `every language can be selected`() {
        assertEquals(LanguageOverride.entries.toSet(), LanguageCommand.LITERALS.values.toSet())
    }
}
