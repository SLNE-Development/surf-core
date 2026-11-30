package dev.slne.surf.core.core.common.permission

import java.util.UUID
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class SurfPermissionsTest {

    /** [SurfPermissions] is global: every test uses nodes of its own. */
    private fun uniqueNode() = "surf.core.test.${UUID.randomUUID()}"

    @Test
    fun `create returns the node and declares it once`() {
        val node = uniqueNode()

        assertEquals(node, SurfPermissions.create(node))
        assertEquals(node, SurfPermissions.create(node))

        assertEquals(1, SurfPermissions.nodes.count { it == node })
    }

    @Test
    fun `a registrar gets existing nodes on attach and later nodes once`() {
        val before = SurfPermissions.create(uniqueNode())
        val received = mutableListOf<String>()

        SurfPermissions.attach { received += it }.use {
            assertTrue(before in received)

            val later = uniqueNode()
            SurfPermissions.create(later)
            SurfPermissions.create(later)
            assertEquals(1, received.count { it == later })
        }

        val afterDetach = SurfPermissions.create(uniqueNode())
        assertTrue(afterDetach !in received)
    }

    @Test
    fun `nodes with whitespace are rejected`() {
        assertThrows<IllegalArgumentException> { SurfPermissions.create("surf.core. test") }
        assertThrows<IllegalArgumentException> { SurfPermissions.create(" ") }
    }

    @Test
    fun `declareAll declares the nodes of every group`() {
        CorePermissions.declareAll()

        val nodes = SurfPermissions.nodes
        assertTrue(CorePermissions.Admin.ROOT in nodes)
        assertTrue("surf.core.team.teamchat" in nodes)
        assertTrue("surf.core.command.hub" in nodes)
    }
}
