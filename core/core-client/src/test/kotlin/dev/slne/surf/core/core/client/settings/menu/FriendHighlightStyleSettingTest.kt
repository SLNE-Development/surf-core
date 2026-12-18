package dev.slne.surf.core.core.client.settings.menu

import dev.slne.surf.core.api.settings.setting.FriendHighlightStyle
import dev.slne.surf.core.api.settings.setting.SettingKeys
import dev.slne.surf.core.core.client.i18n.TestTranslations
import dev.slne.surf.core.core.client.tab.entry.ShownEntry
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class FriendHighlightStyleSettingTest {
    private val key = SettingKeys.FRIEND_HIGHLIGHT_STYLE
    private val display = settingKeyMappings.getValue(key.name)

    @BeforeEach
    fun loadTranslations() = TestTranslations.load()

    @Test
    fun `friends are bold by default and the style is stored by name`() {
        assertEquals(FriendHighlightStyle.BOLD, key.defaultValue)
        assertEquals("UNDERLINE", key.serialize(FriendHighlightStyle.UNDERLINE))
        assertEquals(FriendHighlightStyle.NONE, key.deserialize("none"))
        assertEquals(FriendHighlightStyle.BOLD, key.deserialize("unknown"))
    }

    @Test
    fun `menu offers every style and cycles through them`() {
        assertEquals(FriendHighlightStyle.entries.map { it.name }, display.options.map { it.value })
        assertEquals("BOLD", display.nextValue("NONE"))
        assertEquals("UNDERLINE", display.nextValue("BOLD"))
        assertEquals("NONE", display.nextValue("UNDERLINE"))
        assertEquals("Unterstrichen", display.optionOf("underline")?.label("de"))
        assertEquals("Bold", display.optionOf("bold")?.label("en"))
    }

    @Test
    fun `a shown entry hands out the name of the chosen style`() {
        val plain = Component.text("plain")
        val bold = Component.text("bold")
        val underlined = Component.text("underlined")
        val entry = ShownEntry(object : Audience {}, plain, 0, bold, underlined)

        assertEquals(plain, entry.nameFor(FriendHighlightStyle.NONE))
        assertEquals(bold, entry.nameFor(FriendHighlightStyle.BOLD))
        assertEquals(underlined, entry.nameFor(FriendHighlightStyle.UNDERLINE))
    }
}
