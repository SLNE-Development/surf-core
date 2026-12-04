package dev.slne.surf.core.launcher.server.ping

import dev.slne.surf.core.launcher.server.ping.ReachabilityTracker.Transition
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ReachabilityTrackerTest {
    @Test
    fun `single failures below the threshold are not reported`() {
        val tracker = ReachabilityTracker(3)
        assertNull(tracker.record(false))
        assertNull(tracker.record(false))
        assertNull(tracker.record(true))
        assertNull(tracker.record(false))
        assertNull(tracker.record(false))
    }

    @Test
    fun `unreachable is reported once and recovery once`() {
        val tracker = ReachabilityTracker(2)
        val transitions = listOf(true, false, false, false, false, true, true, false, false)
            .map(tracker::record)
        assertEquals(
            listOf(
                null, null, Transition.BECAME_UNREACHABLE, null, null,
                Transition.BECAME_REACHABLE, null, null, Transition.BECAME_UNREACHABLE
            ),
            transitions
        )
    }

    @Test
    fun `pinger reports the first answer as online and later only transitions`() = runBlocking {
        val answers = ArrayDeque(listOf(false, true, false, false, true))
        var online = false
        var pings = 0
        val transitions = mutableListOf<Transition>()
        val pinger = MinecraftServerPinger(
            host = "127.0.0.1",
            port = 1,
            interval = 1.milliseconds,
            timeoutMillis = 1,
            failureThreshold = 2,
            ping = { _, _, _ -> pings++; answers.removeFirst() }
        )

        pinger.monitor(
            isAlive = { answers.isNotEmpty() },
            isOnline = { online },
            onFirstReachable = { online = true },
            onTransition = { transitions += it }
        )

        assertEquals(5, pings)
        assertEquals(listOf(Transition.BECAME_UNREACHABLE, Transition.BECAME_REACHABLE), transitions)
    }
}
