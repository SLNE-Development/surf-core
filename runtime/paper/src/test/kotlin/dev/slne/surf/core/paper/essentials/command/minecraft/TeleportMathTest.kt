package dev.slne.surf.core.paper.essentials.command.minecraft

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TeleportMathTest {
    private val delta = 1.0e-4f

    @Test
    fun `positions inside the vanilla bounds are allowed`() {
        assertTrue(isInVanillaSpawnableBounds(0.0, 64.0, 0.0))
        assertTrue(isInVanillaSpawnableBounds(29_999_999.9, 19_999_999.9, -30_000_000.0))
    }

    @Test
    fun `positions outside the vanilla bounds are rejected`() {
        assertFalse(isInVanillaSpawnableBounds(30_000_000.0, 0.0, 0.0))
        assertFalse(isInVanillaSpawnableBounds(0.0, 0.0, -30_000_000.1))
        assertFalse(isInVanillaSpawnableBounds(0.0, 20_000_000.0, 0.0))
        assertFalse(isInVanillaSpawnableBounds(0.0, -20_000_000.5, 0.0))
        assertFalse(isInVanillaSpawnableBounds(Double.NaN, 0.0, 0.0))
    }

    @Test
    fun `degrees wrap into -180 until 180`() {
        assertEquals(0.0f, wrapTeleportDegrees(360.0f), delta)
        assertEquals(-180.0f, wrapTeleportDegrees(180.0f), delta)
        assertEquals(170.0f, wrapTeleportDegrees(-190.0f), delta)
        assertEquals(-90.0f, wrapTeleportDegrees(270.0f), delta)
    }

    @Test
    fun `looking along the axes matches minecraft yaw`() {
        // +z is south (yaw 0), -x is east... in minecraft: yaw 90 looks to -x, yaw -90 to +x
        assertEquals(0.0f, teleportLookRotation(0.0, 0.0, 0.0, 0.0, 0.0, 5.0).yaw, delta)
        assertEquals(90.0f, teleportLookRotation(0.0, 0.0, 0.0, -5.0, 0.0, 0.0).yaw, delta)
        assertEquals(-90.0f, teleportLookRotation(0.0, 0.0, 0.0, 5.0, 0.0, 0.0).yaw, delta)
        assertEquals(-180.0f, teleportLookRotation(0.0, 0.0, 0.0, 0.0, 0.0, -5.0).yaw, delta)
    }

    @Test
    fun `looking up gives a negative pitch`() {
        assertEquals(-45.0f, teleportLookRotation(0.0, 0.0, 0.0, 0.0, 1.0, 1.0).pitch, delta)
        assertEquals(90.0f, teleportLookRotation(0.0, 5.0, 0.0, 0.0, 0.0, 0.0).pitch, delta)
    }

    @Test
    fun `without rotation the entity keeps its own`() {
        val own = TeleportRotation(33.0f, -12.0f)
        assertEquals(own, resolveTeleportRotation(own, null, 0.0, 0.0, 0.0, null))
    }

    @Test
    fun `an explicit rotation replaces the own one and is normalized`() {
        val result = resolveTeleportRotation(
            TeleportRotation(33.0f, -12.0f), TeleportRotation(270.0f, 120.0f), 0.0, 0.0, 0.0, null
        )
        assertEquals(TeleportRotation(-90.0f, 90.0f), result)
    }

    @Test
    fun `facing looks from the destination`() {
        val result = resolveTeleportRotation(
            TeleportRotation(33.0f, -12.0f), null, 10.0, 64.0, 10.0, Triple(10.0, 64.0, 20.0)
        )
        assertEquals(0.0f, result.yaw, delta)
        assertEquals(0.0f, result.pitch, delta)
    }

    @Test
    fun `the destination suggests selectors only to senders who may use them`() {
        assertEquals(listOf("@a", "@e", "@n", "@p", "@r", "@s"), selectorSuggestions("@", allowed = true))
        assertEquals(listOf("@p"), selectorSuggestions("@P", allowed = true))
        assertEquals(emptyList<String>(), selectorSuggestions("Ste", allowed = true))
        assertEquals(emptyList<String>(), selectorSuggestions("", allowed = false))
    }
}
