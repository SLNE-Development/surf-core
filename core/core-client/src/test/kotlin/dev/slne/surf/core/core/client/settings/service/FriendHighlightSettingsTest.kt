@file:Suppress("DEPRECATION")

package dev.slne.surf.core.core.client.settings.service

import dev.slne.surf.core.api.settings.setting.FriendHighlightStyle
import dev.slne.surf.core.api.settings.setting.SettingKeys
import java.util.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FriendHighlightSettingsTest {
    private val player = UUID.randomUUID()
    private val style = SettingKeys.FRIEND_HIGHLIGHT_STYLE.name
    private val bold = SettingKeys.FRIEND_HIGHLIGHT_BOLD.name

    private fun linked(values: Map<String, String>, currentStyle: String? = null) =
        FriendHighlightSettings.linkedValues(player, values) { _, name -> if (name == style) currentStyle else null }

    @Test
    fun `the legacy key keeps its published name and default`() {
        assertEquals("friend:highlight-bold", bold)
        assertEquals(true, SettingKeys.FRIEND_HIGHLIGHT_BOLD.defaultValue)
    }

    @Test
    fun `saving a style also saves whether friends are highlighted at all`() {
        assertEquals(mapOf(bold to "false"), linked(mapOf(style to "NONE")))
        assertEquals(mapOf(bold to "true"), linked(mapOf(style to "BOLD")))
        assertEquals(mapOf(bold to "true"), linked(mapOf(style to "UNDERLINE")))
    }

    @Test
    fun `turning the legacy boolean off turns the style off`() {
        assertEquals(mapOf(style to "NONE"), linked(mapOf(bold to "false"), currentStyle = "UNDERLINE"))
        assertEquals(mapOf(style to "NONE"), linked(mapOf(bold to "false")))
    }

    @Test
    fun `turning the legacy boolean on revives bold but keeps another style`() {
        assertEquals(mapOf(style to "BOLD"), linked(mapOf(bold to "true"), currentStyle = "NONE"))
        assertEquals(emptyMap<String, String>(), linked(mapOf(bold to "true"), currentStyle = "UNDERLINE"))
        assertEquals(emptyMap<String, String>(), linked(mapOf(bold to "true"), currentStyle = null))
    }

    @Test
    fun `nothing is linked when neither or both are saved`() {
        assertEquals(emptyMap<String, String>(), linked(mapOf("chat:pings" to "false")))
        assertEquals(emptyMap<String, String>(), linked(mapOf(style to "UNDERLINE", bold to "true")))
    }

    @Test
    fun `the legacy boolean saved by an older server decides whether friends are highlighted`() {
        val effective = FriendHighlightSettings::effectiveStyle
        assertEquals(FriendHighlightStyle.NONE, effective(FriendHighlightStyle.UNDERLINE, false))
        assertEquals(FriendHighlightStyle.BOLD, effective(FriendHighlightStyle.NONE, true))
        assertEquals(FriendHighlightStyle.UNDERLINE, effective(FriendHighlightStyle.UNDERLINE, true))
        assertEquals(FriendHighlightStyle.BOLD, effective(FriendHighlightStyle.BOLD, true))
    }
}
