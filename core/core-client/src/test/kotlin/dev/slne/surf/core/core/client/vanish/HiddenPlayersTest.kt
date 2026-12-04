package dev.slne.surf.core.core.client.vanish

import java.util.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HiddenPlayersTest {
    private val hidden = HiddenPlayers()
    private val viewer = UUID.randomUUID()
    private val target = UUID.randomUUID()

    @Test
    fun `a target that is visible and stays visible changes nothing`() {
        assertNull(hidden.update(viewer, target, visible = true))
        assertFalse(hidden.isHidden(viewer, target))
        assertFalse(hidden.hidesAny(viewer))
    }

    @Test
    fun `hiding is reported once, however often the rule is evaluated`() {
        assertEquals(HiddenPlayers.Change.HIDE, hidden.update(viewer, target, visible = false))
        assertNull(hidden.update(viewer, target, visible = false))
        assertTrue(hidden.isHidden(viewer, target))
        assertTrue(hidden.hidesAny(viewer))
    }

    @Test
    fun `a hidden target shown again is reported once`() {
        hidden.update(viewer, target, visible = false)

        assertEquals(HiddenPlayers.Change.SHOW, hidden.update(viewer, target, visible = true))
        assertNull(hidden.update(viewer, target, visible = true))
        assertFalse(hidden.isHidden(viewer, target))
    }

    @Test
    fun `a viewer never hides themself`() {
        assertNull(hidden.update(viewer, viewer, visible = false))
        assertFalse(hidden.isHidden(viewer, viewer))
    }

    @Test
    fun `a viewer who left starts from nothing, the others keep hiding them until they rejoin`() {
        hidden.update(viewer, target, visible = false)
        hidden.update(target, viewer, visible = false)

        hidden.forgetViewer(viewer)

        assertFalse(hidden.isHidden(viewer, target))
        assertTrue(hidden.isHidden(target, viewer), "the packets about the leave must stay filtered")
    }
}
