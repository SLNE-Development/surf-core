package dev.slne.surf.core.launcher.server

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

class ServerStopperTest {
    private fun longRunningChild(): Process {
        val windows = System.getProperty("os.name").lowercase().contains("win")
        val command = if (windows) listOf("ping", "-n", "60", "127.0.0.1") else listOf("sleep", "60")
        return ProcessBuilder(command).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
    }

    @Test
    fun `a running server is stopped without waiting for it to end by itself`() {
        val process = longRunningChild()
        val started = System.nanoTime()
        val outcome = ServerStopper.stop(process, timeoutSeconds = 20)
        val seconds = (System.nanoTime() - started) / 1_000_000_000

        assertFalse(process.isAlive)
        // destroy() ends these children at once (no kill needed); the point is: no hang until exit.
        assertEquals(ServerStopper.Outcome.STOPPED, outcome)
        assert(seconds < 20) { "stop took $seconds s" }
    }

    @Test
    fun `nothing to stop`() {
        assertEquals(ServerStopper.Outcome.NOT_RUNNING, ServerStopper.stop(null, 1))
    }
}
