package dev.slne.surf.core.core.client.join

import java.util.*
import kotlin.time.Duration.Companion.seconds
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ArrivalReservationsTest {
    private var now = 0L
    private val reservations = ArrivalReservations(10.seconds) { now }

    @Test
    fun `a reservation holds a place until the player arrives`() {
        val uuid = UUID.randomUUID()
        reservations.reserve(uuid)
        reservations.reserve(UUID.randomUUID())
        assertEquals(2, reservations.pending())

        assertTrue(reservations.consume(uuid))
        assertEquals(1, reservations.pending())
        assertFalse(reservations.consume(uuid), "used up")
    }

    @Test
    fun `an expired reservation frees the place and does not cover the arrival`() {
        val uuid = UUID.randomUUID()
        reservations.reserve(uuid)
        now += 11_000

        assertEquals(0, reservations.pending())
        assertFalse(reservations.consume(uuid))
    }

    @Test
    fun `a new check replaces the old reservation`() {
        val uuid = UUID.randomUUID()
        reservations.reserve(uuid)
        reservations.release(uuid)
        reservations.reserve(uuid)

        assertEquals(1, reservations.pending())
    }

    @Test
    fun `reserveIf counts the other players on their way and replaces the own reservation`() {
        val uuid = UUID.randomUUID()
        reservations.reserve(UUID.randomUUID())
        reservations.reserve(uuid)

        var seen = -1
        assertTrue(reservations.reserveIf(uuid) { pending -> seen = pending; pending < 2 })
        assertEquals(1, seen, "the own earlier reservation is not counted")
        assertEquals(2, reservations.pending())

        assertFalse(reservations.reserveIf(UUID.randomUUID()) { pending -> pending < 2 })
        assertEquals(2, reservations.pending())
    }
}
