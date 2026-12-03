package dev.slne.surf.core.core.client.tab.entry

import java.util.*
import kotlinx.coroutines.runBlocking
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ClanTagsTest {

    private val uuid = UUID.randomUUID()
    private val tag = Component.text(" [CLAN]")

    private var lookup: ClanLookup = ClanLookup.Resolved(tag)
    private val clanTags = ClanTags { lookup }

    /** Renders [uuid] and returns the clan tags the entry was shown with, in order. */
    private fun render(stillHere: Boolean = true): List<Component?> = runBlocking {
        val shown = mutableListOf<Component?>()
        clanTags.render(uuid, stillHere = { stillHere }) { shown += it }
        shown
    }

    @Test
    fun `the first render shows the entry at once and again with its tag`() {
        assertEquals(listOf(null, tag), render())
    }

    @Test
    fun `an unchanged clan member is shown once with the tag it had`() {
        render()

        assertEquals(listOf(tag), render(), "no step without the tag, no second packet")
    }

    @Test
    fun `a player without a clan is shown once on the first render`() {
        lookup = ClanLookup.Resolved(null)

        assertEquals(listOf<Component?>(null), render())
        assertEquals(listOf<Component?>(null), render())
    }

    @Test
    fun `a changed tag is shown after the remembered one`() {
        render()
        val other = Component.text(" [NEW]")
        lookup = ClanLookup.Resolved(other)

        assertEquals(listOf(tag, other), render())
        assertEquals(listOf(other), render())
    }

    @Test
    fun `leaving the clan removes the tag`() {
        render()
        lookup = ClanLookup.Resolved(null)

        assertEquals(listOf(tag, null), render())
    }

    @Test
    fun `a failed lookup keeps what was shown`() {
        render()
        lookup = ClanLookup.Failed

        assertEquals(listOf(tag), render())
        lookup = ClanLookup.Resolved(tag)
        assertEquals(listOf(tag), render(), "the tag is still remembered")
    }

    @Test
    fun `a player who left during the lookup is not remembered`() {
        render(stillHere = false)

        assertEquals(listOf(null, tag), render(), "the next session starts from nothing again")
    }

    @Test
    fun `a forgotten player starts from nothing again`() {
        render()
        clanTags.forget(uuid)

        assertEquals(listOf(null, tag), render())
    }

    @Test
    fun `the order is applied only when it changed`() {
        val audience = object : Audience {}
        val first = ShownEntry(audience, Component.text("a"), 10)

        assertTrue(first.changesOrderOf(null), "the first entry of a player sets the order")
        assertFalse(ShownEntry(audience, Component.text("b"), 10).changesOrderOf(first))
        assertTrue(ShownEntry(audience, Component.text("a"), 20).changesOrderOf(first))
        assertTrue(
            ShownEntry(object : Audience {}, Component.text("a"), 10).changesOrderOf(first),
            "a new session of the player gets the order again"
        )
    }
}
