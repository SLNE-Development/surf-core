package dev.slne.surf.core.core.client.clan.api

import dev.slne.surf.core.api.clan.clan.ClanTagColor
import java.util.*
import net.kyori.adventure.text.format.NamedTextColor
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ClanCreateBuilderTest {
    private val owner = UUID.randomUUID()

    @Test
    fun `keeps the options set in the additional block`() {
        val tagColor = ClanTagColor(foregroundColor = NamedTextColor.RED)

        val builder = clanCreateBuilder(owner, "Wolves", "WLF") {
            description("Howling together")
            discordInvite("https://discord.gg/wolves")
            tagColor(tagColor)
        }

        assertEquals("Wolves", builder.name)
        assertEquals("WLF", builder.tag)
        assertEquals(owner, builder.owner)
        assertEquals("Howling together", builder.description)
        assertEquals("https://discord.gg/wolves", builder.discordInvite)
        assertEquals(tagColor, builder.tagColor)
    }

    @Test
    fun `leaves the options unset without an additional block`() {
        val builder = clanCreateBuilder(owner, "Wolves", "WLF") {}

        assertNull(builder.description)
        assertNull(builder.discordInvite)
        assertNull(builder.tagColor)
    }
}
