package dev.slne.surf.core.paper.essentials.listener

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class WorldEntryTest {
    @Test
    fun `unlocked worlds and moves within a world are allowed`() {
        assertEquals(WorldEntry.ALLOWED, worldEntry(sameWorld = false, locked = false, isPlayer = true, hasBypass = false))
        assertEquals(WorldEntry.ALLOWED, worldEntry(sameWorld = true, locked = true, isPlayer = true, hasBypass = false))
        assertEquals(WorldEntry.ALLOWED, worldEntry(sameWorld = true, locked = true, isPlayer = false, hasBypass = false))
    }

    @Test
    fun `a locked world refuses players without the bypass and every other entity`() {
        assertEquals(WorldEntry.DENIED, worldEntry(sameWorld = false, locked = true, isPlayer = true, hasBypass = false))
        assertEquals(WorldEntry.DENIED, worldEntry(sameWorld = false, locked = true, isPlayer = false, hasBypass = false))
        assertEquals(WorldEntry.BYPASSED, worldEntry(sameWorld = false, locked = true, isPlayer = true, hasBypass = true))
    }
}
