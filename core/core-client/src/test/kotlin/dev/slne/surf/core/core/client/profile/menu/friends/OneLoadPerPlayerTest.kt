package dev.slne.surf.core.core.client.profile.menu.friends

import java.util.*
import kotlin.time.Duration.Companion.seconds
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlinx.coroutines.runBlocking

class OneLoadPerPlayerTest {

    private var now = 0L
    private val loads = OneLoadPerPlayer(maxAge = 30.seconds, nanoTime = { now })
    private val player = UUID.randomUUID()

    /** Keeps launched blocks until [runPending] runs them, like a dispatcher that has not got to them yet. */
    private val pending = mutableListOf<suspend () -> Unit>()
    private val later: (suspend () -> Unit) -> Unit = { pending += it }

    private fun runPending() = runBlocking { pending.toList().also { pending.clear() }.forEach { it() } }

    @Test
    fun `a second click while loading is ignored`() {
        var runs = 0

        assertTrue(loads.launch(player, later) { runs++ })
        assertFalse(loads.launch(player, later) { runs++ }, "the action must not be sent twice")
        runPending()

        assertEquals(1, runs)
    }

    @Test
    fun `the next click after the load finished is handled`() {
        loads.launch(player, later) {}
        runPending()

        assertFalse(loads.isLoading(player))
        assertTrue(loads.launch(player, later) {})
    }

    @Test
    fun `a failing load does not lock the player out`() {
        loads.launch(player, later) { error("service unreachable") }
        assertThrows<IllegalStateException> { runPending() }

        assertFalse(loads.isLoading(player))
    }

    @Test
    fun `a launch that fails right away does not lock the player out`() {
        assertThrows<IllegalStateException> { loads.launch(player, { error("plugin disabled") }) {} }

        assertFalse(loads.isLoading(player))
    }

    @Test
    fun `players load independently`() {
        loads.launch(player, later) {}

        assertTrue(loads.launch(UUID.randomUUID(), later) {})
    }

    @Test
    fun `a load that never finishes stops blocking the player after a while`() {
        loads.launch(player, later) {}
        pending.clear() // dropped, as when the player's scheduler retires after a quit

        assertFalse(loads.launch(player, later) {})
        now += 30.seconds.inWholeNanoseconds
        assertTrue(loads.launch(player, later) {})
    }
}
