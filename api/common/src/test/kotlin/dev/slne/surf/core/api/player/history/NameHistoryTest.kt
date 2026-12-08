package dev.slne.surf.core.api.player.history

import dev.slne.surf.core.api.player.history.name.NameHistory
import dev.slne.surf.core.api.player.history.name.NameHistoryEntry
import java.time.OffsetDateTime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NameHistoryTest {
    private val now = OffsetDateTime.now()
    private val history = NameHistory(
        listOf(NameHistoryEntry("Old", now.minusDays(3)), NameHistoryEntry("Current", now)),
    )

    @Test
    fun `latest is the most recently used name`() {
        assertEquals("Current", history.latest?.name)
        assertNull(NameHistory(emptyList()).latest)
    }

    @Test
    fun `contains ignores case`() {
        assertTrue("old" in history)
        assertFalse("never" in history)
    }
}
