package dev.slne.surf.core.core.client.vanish

import dev.slne.surf.core.api.player.PlayerViewer
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.common.permission.CorePermissions
import java.util.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PlayerVisibilityTest {
    private val visible = SurfPlayer(UUID.randomUUID())
    private val vanished = SurfPlayer(UUID.randomUUID())
    private val online = listOf(visible, vanished)

    /** The names the players are online with (the session map in production). */
    private val names = mapOf(visible to "Alice", vanished to "Vanessa")
    private val nameOf = { player: SurfPlayer -> names[player] }

    /** Vanessa is vanished with priority 5. */
    private val visibility = PlayerVisibility { if (it == vanished.uuid) 5 else null }

    private val normalSender = PlayerViewer(UUID.randomUUID(), { false })
    private val bypassSender = PlayerViewer(UUID.randomUUID(), { it == CorePermissions.Vanish.VANISH_BYPASS })
    private val vanishedSelf = PlayerViewer(vanished.uuid, { false })

    private fun staff(priority: Int?) = PlayerViewer(
        UUID.randomUUID(),
        { it == CorePermissions.Vanish.TEAM_VANISH },
        { listOfNotNull(priority?.let { "${CorePermissions.Vanish.VANISH_PRIORITY}.$it" }).asSequence() },
    )

    private fun onlineNames(viewer: PlayerViewer, input: String = "") =
        visibility.onlinePlayerNames(viewer, input, online = online, nameOf = nameOf)

    @Test
    fun `a viewer with an equal priority sees the vanished player`() {
        assertTrue(visibility.canSee(staff(5), vanished.uuid))
    }

    @Test
    fun `a viewer with a higher priority sees the vanished player`() {
        assertTrue(visibility.canSee(staff(7), vanished.uuid))
        assertEquals(listOf("Alice", "Vanessa"), onlineNames(staff(7)))
    }

    @Test
    fun `a viewer with a lower priority does not see the vanished player`() {
        assertFalse(visibility.canSee(staff(4), vanished.uuid))
        assertFalse(visibility.canSee(staff(null), vanished.uuid)) // team member without node: priority 0
        assertEquals(listOf("Alice"), onlineNames(staff(4)))
    }

    @Test
    fun `a priority node without the team permission still counts`() {
        val viewer = PlayerViewer(UUID.randomUUID(), { false }, { sequenceOf("${CorePermissions.Vanish.VANISH_PRIORITY}.9") })
        assertTrue(visibility.canSee(viewer, vanished.uuid))
    }

    @Test
    fun `everyone sees a player who is not vanished`() {
        assertTrue(visibility.canSee(normalSender, visible.uuid))
        assertTrue(visibility.canSee(staff(0), visible.uuid))
    }

    @Test
    fun `a team member without a priority node sees players vanished with priority 0`() {
        val lowVisibility = PlayerVisibility { if (it == vanished.uuid) 0 else null }
        assertTrue(lowVisibility.canSee(staff(null), vanished.uuid))
        assertFalse(lowVisibility.canSee(normalSender, vanished.uuid))
    }

    @Test
    fun `a vanished player is hidden from a normal sender`() {
        assertFalse(visibility.canSee(normalSender, vanished.uuid))
        assertTrue(visibility.canSee(normalSender, visible.uuid))

        assertEquals(listOf(visible), visibility.onlinePlayers(normalSender, online))
        assertEquals(listOf("Alice"), onlineNames(normalSender))
    }

    @Test
    fun `a sender with the bypass permission sees vanished players`() {
        assertTrue(visibility.canSee(bypassSender, vanished.uuid))
        assertEquals(listOf("Alice", "Vanessa"), onlineNames(bypassSender))
    }

    @Test
    fun `a vanished player sees themself`() {
        assertTrue(visibility.canSee(vanishedSelf, vanished.uuid))
        assertEquals(listOf("Alice", "Vanessa"), onlineNames(vanishedSelf))
    }

    @Test
    fun `the console sees vanished players`() {
        assertTrue(visibility.canSee(PlayerViewer.CONSOLE, vanished.uuid))
    }

    @Test
    fun `names are filtered by the typed prefix ignoring case`() {
        assertEquals(listOf("Vanessa"), onlineNames(bypassSender, "va"))
        assertEquals(emptyList<String>(), onlineNames(normalSender, "va"))
    }

    @Test
    fun `resolving a hidden player by name behaves like an offline player`() {
        val lookup = { name: String -> online.firstOrNull { nameOf(it).equals(name, ignoreCase = true) } }

        assertNull(visibility.findOnlinePlayer(normalSender, "vanessa", lookup))
        assertNull(visibility.findOnlinePlayer(normalSender, "Bob", lookup))
        assertEquals(visible, visibility.findOnlinePlayer(normalSender, "alice", lookup))
        assertEquals(vanished, visibility.findOnlinePlayer(bypassSender, "vanessa", lookup))
        assertEquals(vanished, visibility.findOnlinePlayer(vanishedSelf, "Vanessa", lookup))

        val isOnline = { uuid: UUID -> online.any { it.uuid == uuid } }
        assertNull(visibility.findOnlinePlayer(normalSender, vanished.uuid, isOnline))
        assertEquals(vanished, visibility.findOnlinePlayer(bypassSender, vanished.uuid, isOnline))
        assertNull(visibility.findOnlinePlayer(bypassSender, UUID.randomUUID(), isOnline))
    }

    @Test
    fun `offline suggestions list a hidden player only among the offline names`() {
        val offlineNames = listOf("Aaron", "Vanessa", "Zoe")
        val byPrefix = { prefix: String, limit: Int ->
            offlineNames.filter { it.startsWith(prefix, ignoreCase = true) }.take(limit)
        }

        assertEquals(
            listOf("Alice", "Aaron", "Vanessa", "Zoe"),
            visibility.offlinePlayerNames(normalSender, "", online = online, nameOf = nameOf, offlineNamesByPrefix = byPrefix)
        )
        assertEquals(
            listOf("Alice", "Vanessa", "Aaron", "Zoe"),
            visibility.offlinePlayerNames(bypassSender, "", online = online, nameOf = nameOf, offlineNamesByPrefix = byPrefix)
        )
        assertEquals(
            listOf("Vanessa"),
            visibility.offlinePlayerNames(normalSender, "v", online = online, nameOf = nameOf, offlineNamesByPrefix = byPrefix)
        )
    }

    @Test
    fun `offline suggestions respect the limit`() {
        val byPrefix = { _: String, limit: Int -> listOf("Aaron", "Zoe").take(limit) }

        assertEquals(
            listOf("Alice", "Aaron"),
            visibility.offlinePlayerNames(
                normalSender, "", limit = 2, online = online, nameOf = nameOf, offlineNamesByPrefix = byPrefix
            )
        )
    }
}
