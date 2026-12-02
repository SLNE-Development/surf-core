package dev.slne.surf.core.core.client.tab.command

import dev.slne.surf.api.core.messages.adventure.plain
import dev.slne.surf.core.core.client.i18n.TestTranslations
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class TabCommandsTest {

    @BeforeEach
    fun loadTexts() = TestTranslations.load()

    @Test
    fun `a reload names the feature and its duration`() {
        assertTrue(
            TabCommands.reloadMessage(true, 12, "de").plain()
                .endsWith("Die Konfiguration von tab wurde neu geladen (12ms).")
        )
        assertTrue(
            TabCommands.reloadMessage(true, 12, "en").plain()
                .endsWith("The configuration of tab was reloaded (12ms).")
        )
    }

    @Test
    fun `a failed reload keeps the previous configuration`() {
        assertTrue(
            TabCommands.reloadMessage(false, 12, "de").plain()
                .endsWith("Die Konfiguration von tab konnte nicht neu geladen werden. Die bisherige Konfiguration bleibt aktiv.")
        )
        assertTrue(
            TabCommands.reloadMessage(false, 12, "en").plain()
                .endsWith("The configuration of tab could not be reloaded. The previous configuration stays active.")
        )
    }
}
