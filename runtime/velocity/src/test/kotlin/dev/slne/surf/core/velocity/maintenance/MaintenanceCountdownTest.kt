package dev.slne.surf.core.velocity.maintenance

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MaintenanceCountdownTest {
    private val countdown = MaintenanceCountdown(server = null, startedAt = 0, enableAt = 300_000)

    @Test
    fun `remaining seconds round up and stop at zero`() {
        assertEquals(300, countdown.remainingSeconds(0))
        assertEquals(1, countdown.remainingSeconds(299_001))
        assertEquals(0, countdown.remainingSeconds(300_000))
        assertEquals(0, countdown.remainingSeconds(400_000))
    }

    @Test
    fun `the start is announced, then only thresholds`() {
        assertEquals(300, countdown.announcement(null, 300))
        assertNull(countdown.announcement(300, 299))
        assertEquals(180, countdown.announcement(181, 180))
        assertNull(countdown.announcement(180, 180))
    }

    @Test
    fun `a threshold skipped between two checks is still announced`() {
        assertEquals(60, countdown.announcement(61, 59))
    }

    @Test
    fun `long countdowns announce halvings`() {
        assertTrue(MaintenanceCountdown.shouldNotify(1800, 3600))
        assertTrue(MaintenanceCountdown.shouldNotify(60, 3600))
        assertFalse(MaintenanceCountdown.shouldNotify(61, 3600))
    }

    @Test
    fun `the local file seeds only when Redis lost the state`() {
        assertEquals(setOf("lobby"), MaintenanceSeed.serversToSeed(false, emptySet(), listOf("lobby")))
        assertEquals(emptySet<String>(), MaintenanceSeed.serversToSeed(true, emptySet(), listOf("lobby")))
        assertEquals(emptySet<String>(), MaintenanceSeed.serversToSeed(false, setOf("event"), listOf("lobby")))
    }
}
