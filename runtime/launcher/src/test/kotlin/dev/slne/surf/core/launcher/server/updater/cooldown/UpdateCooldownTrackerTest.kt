package dev.slne.surf.core.launcher.server.updater.cooldown

import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir

class UpdateCooldownTrackerTest {
    @TempDir
    lateinit var directory: Path

    private var wallMs = 1_000_000L
    private var monotonicNs = 0L

    private fun tracker(path: Path = directory.resolve("last-updates"), diagnostics: MutableList<String> = mutableListOf()) =
        UpdateCooldownTracker(
            persistencePath = path,
            cooldownMs = 60_000,
            wallClock = { wallMs },
            monotonicClock = { monotonicNs },
            diagnostic = { diagnostics += it },
        )

    private fun advance(ms: Long) {
        wallMs += ms
        monotonicNs += TimeUnit.MILLISECONDS.toNanos(ms)
    }

    @Test
    fun `an updated plugin is on cooldown until the cooldown has passed`() {
        val tracker = tracker()
        tracker.markUpdated("surf-core-paper")

        advance(59_001)
        assertTrue(tracker.isOnCooldown("surf-core-paper"))
        assertEquals(1, tracker.remainingSeconds("surf-core-paper"))

        advance(999)
        assertFalse(tracker.isOnCooldown("surf-core-paper"))
        assertEquals(0, tracker.remainingSeconds("surf-core-paper"))
        assertFalse(tracker.isOnCooldown("never-updated"))
    }

    @Test
    fun `a wall clock jump does not end the cooldown while the process runs`() {
        val tracker = tracker()
        tracker.markUpdated("surf-core-paper")

        wallMs += TimeUnit.HOURS.toMillis(5)

        assertTrue(tracker.isOnCooldown("surf-core-paper"))
    }

    @Test
    fun `the cooldown survives a restart through the persisted wall clock time`() = runBlocking {
        val first = tracker()
        first.markUpdated("surf-core-paper")
        first.persist()

        advance(30_000)
        monotonicNs = 0 // a new process starts its monotonic clock anew
        val second = tracker()

        assertTrue(second.isOnCooldown("surf-core-paper"))
        assertEquals(30, second.remainingSeconds("surf-core-paper"))
    }

    @Test
    fun `malformed lines are skipped and reported`() {
        val path = directory.resolve("last-updates")
        Files.writeString(path, "surf-core-paper=${wallMs}\nbroken\n=5\nsurf-core-velocity=abc")
        val diagnostics = mutableListOf<String>()

        val tracker = tracker(path, diagnostics)

        assertTrue(tracker.isOnCooldown("surf-core-paper"))
        assertEquals(3, diagnostics.size)
    }

    @Test
    fun `a cooldown must be positive`() {
        assertThrows<IllegalArgumentException> {
            UpdateCooldownTracker(directory.resolve("x"), cooldownMs = 0)
        }
    }
}
