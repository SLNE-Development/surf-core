package dev.slne.surf.core.core.client.nametag.command

import dev.slne.surf.api.core.messages.adventure.plain
import dev.slne.surf.core.core.client.i18n.TestTranslations
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class NametagCommandsTest {

    @BeforeEach
    fun loadTexts() = TestTranslations.load()

    @Test
    fun `a reload names the feature and its duration`() {
        assertTrue(
            NametagCommands.reloadMessage(true, 7, "de").plain()
                .endsWith("Die Konfiguration von nametag wurde neu geladen (7ms).")
        )
        assertTrue(
            NametagCommands.reloadMessage(true, 7, "en").plain()
                .endsWith("The configuration of nametag was reloaded (7ms).")
        )
    }

    @Test
    fun `a failed reload keeps the previous configuration`() {
        assertTrue(
            NametagCommands.reloadMessage(false, 7, "de").plain()
                .endsWith("Die Konfiguration von nametag konnte nicht neu geladen werden. Die bisherige Konfiguration bleibt aktiv.")
        )
        assertTrue(
            NametagCommands.reloadMessage(false, 7, "en").plain()
                .endsWith("The configuration of nametag could not be reloaded. The previous configuration stays active.")
        )
    }
}
