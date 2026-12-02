package dev.slne.surf.core.core.client.chat.message.format

import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.adventure.plain
import dev.slne.surf.core.core.client.i18n.TestTranslations
import java.util.*
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class NameComponentTest {

    @BeforeEach
    fun loadTexts() = TestTranslations.load()

    @Test
    fun `clicking a name suggests a private message`() {
        val click = nameComponent("Keviro", "", "de").clickEvent()

        assertEquals(ClickEvent.Action.SUGGEST_COMMAND, click?.action())
        assertEquals(ClickEvent.suggestCommand("/msg Keviro "), click)
    }

    @Test
    fun `the hover of a name is in the viewer's language`() {
        fun hover(language: String) =
            (nameComponent("Keviro", "", language).hoverEvent()?.value() as Component).plain()

        assertEquals("Klicke, um Keviro eine private Nachricht zu schreiben", hover("de"))
        assertEquals("Click to write Keviro a private message", hover("en"))
        assertEquals(HoverEvent.Action.SHOW_TEXT, nameComponent("Keviro", "", "en").hoverEvent()?.action())
    }

    @Test
    fun `without the teleport permission there is no teleport button`() {
        val name = buildText { appendName("Keviro", UUID.randomUUID(), "", showTeleportButton = false, "de") }

        assertEquals("Keviro", name.plain())
        assertFalse(name.plain().contains("TP"))
    }
}
