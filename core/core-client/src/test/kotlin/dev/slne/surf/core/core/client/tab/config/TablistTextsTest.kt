package dev.slne.surf.core.core.client.tab.config

import dev.slne.surf.api.core.minimessage.miniMessage
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.TestTranslations
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class TablistTextsTest {
    private val formerHeader =
        "<br><#6EA6D9>                        CASTCRAFTER                        <br><#6EA6D9>COMMUNITY SERVER<br><br><#59CCF2><date><gray> - <#59CCF2><time> <gray><> <#59CCF2><players_online><gray> / <#59CCF2><players_max><br><br>"

    @BeforeEach
    fun load() = TestTranslations.load()

    @Test
    fun `translations become MiniMessage templates`() {
        fun convert(text: String) = TablistTexts.toMiniMessage(text)

        assertEquals("<#59CCF2><time><br>x<br>y", convert("<#59CCF2>{time}\nx\\ny"))
        assertEquals("<variable_value>a <bold>b</bold></variable_value>", convert("<var>a <bold>b</bold></var>"))
        assertEquals("<small>abc</small><prefix:info>", convert("<smallcaps>abc</smallcaps><info-prefix/>"))
        assertEquals("<gradient:red:blue>x<gray>", convert("<gradient:red:blue>x\\<gray>"))
        assertEquals("<n> Spieler", convert("{n, plural, one {# Spieler} other {# Spieler}}"))
    }

    @Test
    fun `an empty config or a former default means the translated text`() {
        for (configured in listOf("", "  ", formerHeader)) {
            val source = TablistTexts.source(configured, TablistTexts.HEADER, "en")
            assertTrue(source.translated)
            assertEquals(SurfTranslations.translator.raw("tab.header", "en"), source.text)
        }
        assertEquals("<red>Event", TablistTexts.source("<red>Event", TablistTexts.HEADER, "en").toTemplate())
    }

    @Test
    fun `the German header reads like the former default`() {
        fun plain(template: String) = PlainTextComponentSerializer.plainText().serialize(miniMessage.deserialize(template))

        assertEquals(plain(formerHeader), plain(TablistTexts.source("", TablistTexts.HEADER, "de").toTemplate()))
        assertTrue("You are on" in TablistTexts.source("", TablistTexts.FOOTER, "en").toTemplate())
    }
}
