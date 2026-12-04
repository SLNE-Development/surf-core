package dev.slne.surf.core.paper.essentials.command.minecraft

import java.util.concurrent.atomic.AtomicLong
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RestartStateTest {
    @Test
    fun `joins are open without a restart and during a long countdown`() {
        assertFalse(isJoinBlocked(RestartPhase.Idle, 30))
        assertFalse(isJoinBlocked(RestartPhase.Countdown(AtomicLong(7200)), 30))
    }

    @Test
    fun `joins close in the last seconds and while shutting down`() {
        assertTrue(isJoinBlocked(RestartPhase.Countdown(AtomicLong(30)), 30))
        assertTrue(isJoinBlocked(RestartPhase.Countdown(AtomicLong(0)), 30))
        assertTrue(isJoinBlocked(RestartPhase.ShuttingDown(), 30))
    }

    @Test
    fun `the shutdown waits for players only for a while`() {
        assertTrue(shouldShutDown(playersOnline = 0, ticks = 0))
        assertFalse(shouldShutDown(playersOnline = 2, ticks = 5))
        assertTrue(shouldShutDown(playersOnline = 2, ticks = MAX_SHUTDOWN_TICKS))
    }
}
