package dev.slne.surf.core.core.client.nametag.service

import dev.slne.surf.core.api.nametag.nametag.Nametag
import dev.slne.surf.core.api.nametag.nametag.NametagVisibility
import dev.slne.surf.core.core.client.nametag.config.NametagConfig
import dev.slne.surf.core.core.client.nametag.platform.NametagPlayer
import java.util.*
import net.kyori.adventure.text.Component
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NametagViewsTest {

    /** A viewer that records the team packets it is sent. */
    private class Viewer(override val name: String) : NametagPlayer {
        override val uuid: UUID = UUID.randomUUID()
        override var isOnline = true
        val packets = mutableListOf<String>()

        /** The players this viewer may not see (vanished for them). */
        val hidden = mutableSetOf<UUID>()

        override fun canSee(target: NametagPlayer) = target.uuid !in hidden

        override fun showNametag(teamName: String, nametag: Nametag, config: NametagConfig) {
            packets += "CREATE $teamName ${nametag.prefix.text()}"
        }

        override fun updateNametag(teamName: String, nametag: Nametag, config: NametagConfig) {
            packets += "UPDATE $teamName ${nametag.prefix.text()}"
        }

        override fun hideNametag(teamName: String) {
            packets += "REMOVE $teamName"
        }

        private fun Component.text() = (this as? net.kyori.adventure.text.TextComponent)?.content() ?: ""
    }

    private val views = NametagViews()
    private val viewer = Viewer("Bob")
    private val config = NametagConfig()
    private val team = teamName("Alice", "Bob")

    private fun nametag(prefix: String) = Nametag(Component.text(prefix), "Alice", Component.empty())

    @Test
    fun `the first nametag creates the team, a change updates it`() {
        views.show(viewer, team, nametag("[A]"), config, 1)
        views.show(viewer, team, nametag("[B]"), config, 2)

        assertEquals(listOf("CREATE $team [A]", "UPDATE $team [B]"), viewer.packets)
    }

    @Test
    fun `an unchanged nametag is not sent again`() {
        views.show(viewer, team, nametag("[A]"), config, 1)

        assertFalse(views.show(viewer, team, nametag("[A]"), config, 2))
        assertEquals(1, viewer.packets.size)
    }

    @Test
    fun `a changed config alone is sent as an update`() {
        views.show(viewer, team, nametag("[A]"), config, 1)

        assertTrue(views.show(viewer, team, nametag("[A]"), config.copy(nameTagVisibility = NametagVisibility.NEVER), 1))
        assertEquals("UPDATE $team [A]", viewer.packets.last())
    }

    @Test
    fun `an update arriving before the join creates the team and the older join is dropped`() {
        // The permission update rendered later (generation 2) but was sent before the join (generation 1).
        views.show(viewer, team, nametag("[NEW]"), config, 2)
        views.show(viewer, team, nametag("[OLD]"), config, 1)

        assertEquals(listOf("CREATE $team [NEW]"), viewer.packets, "the old prefix must not win")
    }

    @Test
    fun `only teams the viewer holds are removed`() {
        assertFalse(views.hide(viewer, team), "nothing was ever sent")
        views.show(viewer, team, nametag("[A]"), config, 1)

        assertTrue(views.hide(viewer, team))
        assertEquals("REMOVE $team", viewer.packets.last())
        assertFalse(views.holds(viewer.uuid, team))
    }

    @Test
    fun `a team shown again after it was removed is created again`() {
        views.show(viewer, team, nametag("[A]"), config, 1)
        views.hide(viewer, team)
        views.show(viewer, team, nametag("[A]"), config, 1)

        assertEquals("CREATE $team [A]", viewer.packets.last())
    }

    @Test
    fun `a viewer who reconnects starts from nothing`() {
        views.show(viewer, team, nametag("[A]"), config, 1)
        views.forgetViewer(viewer.uuid)
        views.show(viewer, team, nametag("[A]"), config, 1)

        assertEquals(listOf("CREATE $team [A]", "CREATE $team [A]"), viewer.packets)
    }

    @Test
    fun `nothing is sent to or remembered for a viewer who left`() {
        viewer.isOnline = false

        assertFalse(views.show(viewer, team, nametag("[A]"), config, 1))
        assertFalse(views.holds(viewer.uuid, team), "a rejoin would otherwise never get the team")
        assertTrue(viewer.packets.isEmpty())
    }

    @Test
    fun `no team of a player the viewer may not see is sent, not even its name`() {
        val alice = Viewer("Alice")
        viewer.hidden += alice.uuid

        assertFalse(views.showIfVisible(viewer, alice, nametag("[A]"), config, 1))
        assertTrue(viewer.packets.isEmpty(), "the team name alone reveals the vanished player")
        assertFalse(views.holds(viewer.uuid, team))
    }

    @Test
    fun `the team is created once the viewer may see the player again`() {
        val alice = Viewer("Alice")
        viewer.hidden += alice.uuid
        views.showIfVisible(viewer, alice, nametag("[A]"), config, 1)

        viewer.hidden -= alice.uuid
        assertTrue(views.showIfVisible(viewer, alice, nametag("[A]"), config, 1))
        assertEquals(listOf("CREATE $team [A]"), viewer.packets)
    }

    @Test
    fun `a viewer always gets their own nametag`() {
        viewer.hidden += viewer.uuid

        assertTrue(views.showIfVisible(viewer, viewer, nametag("[A]"), config, 1))
    }

    @Test
    fun `a player another team lets go is put back into their nametag team`() {
        views.show(viewer, team, nametag("[A]"), config, 1)
        views.takenBy("glow", listOf("Alice"), viewer.uuid, "Bob")

        assertEquals(listOf("Alice"), views.releasedBy("glow", listOf("Alice"), viewer.uuid, "Bob"))
    }

    @Test
    fun `removing another team as a whole puts back exactly the players it had taken`() {
        val carol = teamName("Carol", "Bob")
        views.show(viewer, team, nametag("[A]"), config, 1)
        views.show(viewer, carol, Nametag(Component.text("[C]"), "Carol", Component.empty()), config, 1)
        views.takenBy("red", listOf("Alice"), viewer.uuid, "Bob")
        views.takenBy("blue", listOf("Carol"), viewer.uuid, "Bob")

        assertEquals(listOf("Alice"), views.releasedBy("red", null, viewer.uuid, "Bob"))
        assertEquals(emptyList<String>(), views.releasedBy("red", null, viewer.uuid, "Bob"), "they are back already")
        assertEquals(listOf("Carol"), views.releasedBy("blue", null, viewer.uuid, "Bob"))
    }

    @Test
    fun `a player who moved on to a third team is not put back when the second one is removed`() {
        views.show(viewer, team, nametag("[A]"), config, 1)
        views.takenBy("red", listOf("Alice"), viewer.uuid, "Bob")
        views.takenBy("blue", listOf("Alice"), viewer.uuid, "Bob")

        assertEquals(emptyList<String>(), views.releasedBy("red", null, viewer.uuid, "Bob"))
        assertEquals(listOf("Alice"), views.releasedBy("blue", null, viewer.uuid, "Bob"))
    }

    @Test
    fun `a nametag created again wins the player back from the other team`() {
        views.show(viewer, team, nametag("[A]"), config, 1)
        views.takenBy("glow", listOf("Alice"), viewer.uuid, "Bob")
        views.hide(viewer, team)
        views.show(viewer, team, nametag("[A]"), config, 1)

        assertEquals(emptyList<String>(), views.releasedBy("glow", null, viewer.uuid, "Bob"))
        assertEquals(
            listOf("Alice"), views.releasedBy("glow", listOf("Alice"), viewer.uuid, "Bob"),
            "the client disconnects when it has to remove a player from a team they are not in"
        )
    }

    @Test
    fun `players without a nametag and our own teams are left alone`() {
        views.takenBy("glow", listOf("Alice"), viewer.uuid, "Bob")
        assertEquals(emptyList<String>(), views.releasedBy("glow", listOf("Alice"), viewer.uuid, "Bob"))

        views.show(viewer, team, nametag("[A]"), config, 1)
        views.takenBy(team, listOf("Alice"), viewer.uuid, "Bob")
        assertEquals(emptyList<String>(), views.releasedBy(team, null, viewer.uuid, "Bob"))
        assertEquals(emptyList<String>(), views.releasedBy("npc_1", listOf("Shopkeeper"), viewer.uuid, "Bob"))
    }

    @Test
    fun `a nametag removed while another team has the player is not put back`() {
        views.show(viewer, team, nametag("[A]"), config, 1)
        views.takenBy("glow", listOf("Alice"), viewer.uuid, "Bob")
        views.hide(viewer, team)

        assertEquals(emptyList<String>(), views.releasedBy("glow", listOf("Alice"), viewer.uuid, "Bob"))
    }
}
