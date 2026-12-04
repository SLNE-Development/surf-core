package dev.slne.surf.core.paper.essentials.service

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MainWorldTest {
    @Test
    fun `the main world and its nether and end are protected`() {
        assertTrue(isMainWorldName("world", "world"))
        assertTrue(isMainWorldName("world_nether", "world"))
        assertTrue(isMainWorldName("world_the_end", "world"))
    }

    @Test
    fun `other worlds are not`() {
        assertFalse(isMainWorldName("event", "world"))
        assertFalse(isMainWorldName("world2", "world"))
        assertFalse(isMainWorldName("world_nether", "lobby"))
    }
}
