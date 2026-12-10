package dev.slne.surf.core.core.client.settings.menu

import dev.slne.surf.core.api.settings.setting.SettingKeys
import dev.slne.surf.core.core.client.i18n.TestTranslations
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class DirectMessageSettingTest {
    private val display = settingKeyMappings.getValue(SettingKeys.DIRECT_MESSAGES.name)
    private val senders = SettingKeys.DIRECT_MESSAGE_SENDERS.name

    @BeforeEach
    fun loadTranslations() = TestTranslations.load()

    private fun optionFor(enabled: String, sendersValue: String?) =
        display.optionOf(enabled) { name -> if (name == senders) sendersValue else null }

    @Test
    fun `the menu offers everyone, friends only and off`() {
        assertEquals(
            listOf("Von allen", "Nur von Freunden", "Deaktiviert"),
            display.options.map { it.label("de") },
        )
        assertEquals(
            listOf("From everyone", "Friends only", "Disabled"),
            display.options.map { it.label("en") },
        )
    }

    @Test
    fun `the selected option follows both settings`() {
        assertEquals(display.options[0], optionFor("true", "EVERYONE"))
        assertEquals(display.options[1], optionFor("true", "friends"))
        assertEquals(display.options[2], optionFor("false", "FRIENDS"))
        assertEquals(display.options[2], optionFor("false", "EVERYONE"))
    }

    @Test
    fun `selecting an option also selects the senders`() {
        assertEquals(mapOf(senders to "EVERYONE"), display.options[0].linkedValues)
        assertEquals(mapOf(senders to "FRIENDS"), display.options[1].linkedValues)
        assertEquals(emptyMap<String, String>(), display.options[2].linkedValues)
    }

    @Test
    fun `a click cycles through the three options`() {
        val (everyone, friends, off) = display.options
        assertEquals(friends, display.nextOption(everyone))
        assertEquals(off, display.nextOption(friends))
        assertEquals(everyone, display.nextOption(off))
    }

    @Test
    fun `the senders setting has no menu entry of its own`() {
        assertFalse(senders in settingKeyMappings)
    }
}
