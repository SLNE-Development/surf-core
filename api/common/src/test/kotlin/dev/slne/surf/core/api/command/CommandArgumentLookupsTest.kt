package dev.slne.surf.core.api.command

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class CommandArgumentLookupsTest {
    @Test
    fun `online players come first, filtered by the input`() {
        val result = CommandArgumentLookups.mergePlayerSuggestions(
            onlineNames = listOf("Alice", "Bob", "alfred"),
            knownNames = { listOf("Alex") },
            input = "al",
            limit = 10,
        )
        assertEquals(listOf("Alice", "alfred", "Alex"), result)
    }

    @Test
    fun `known names already listed online are not repeated, whatever the case`() {
        val result = CommandArgumentLookups.mergePlayerSuggestions(
            onlineNames = listOf("Alice"),
            knownNames = { listOf("alice", "Alina") },
            input = "",
            limit = 10,
        )
        assertEquals(listOf("Alice", "Alina"), result)
    }

    @Test
    fun `the limit holds and asks for enough known names to fill up`() {
        var asked = -1
        val result = CommandArgumentLookups.mergePlayerSuggestions(
            onlineNames = listOf("A1", "A2"),
            knownNames = { count -> asked = count; listOf("A1", "A3", "A4", "A5") },
            input = "a",
            limit = 3,
        )
        assertEquals(listOf("A1", "A2", "A3"), result)
        assertEquals(3, asked)
    }
}
