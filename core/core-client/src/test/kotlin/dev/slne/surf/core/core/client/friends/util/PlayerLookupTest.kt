package dev.slne.surf.core.core.client.friends.util

import java.util.*
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class PlayerLookupTest {
    private val keviro = UUID.randomUUID()
    private val nameless = UUID.randomUUID()
    private val names = mapOf(keviro to "Keviro")
    private val candidates = listOf(keviro, nameless)

    private fun match(input: String) = runBlocking { matchPlayer(candidates, input) { names[it] } }

    @Test
    fun `matches a name regardless of case`() {
        assertEquals(keviro, match("keviro"))
    }

    @Test
    fun `matches a player without a known name by uuid`() {
        assertEquals(nameless, match(nameless.toString()))
    }

    @Test
    fun `does not match a uuid outside the candidates`() {
        assertNull(match(UUID.randomUUID().toString()))
    }

    @Test
    fun `does not match an unknown name`() {
        assertNull(match("Someone"))
    }

    @Test
    fun `a command names a player without a known name by uuid`() {
        assertEquals("Keviro", commandArgument("Keviro", keviro))
        assertEquals(nameless.toString(), commandArgument(null, nameless))
    }
}
