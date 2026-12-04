package dev.slne.surf.core.core.client.join

import java.util.*
import kotlin.time.Duration

/**
 * Players the proxy was allowed to send to this backend and who have not arrived yet. Each one
 * holds a place until they arrive ([consume]) or [validity] passes, so the `max-players` gate counts
 * them ([pending]) and concurrent approvals cannot fill the server beyond its limit.
 */
class ArrivalReservations(
    private val validity: Duration,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val reservedAt = HashMap<UUID, Long>()

    @Synchronized
    fun reserve(uuid: UUID) {
        purge()
        reservedAt[uuid] = clock()
    }

    /** Drops a reservation of [uuid] without it counting as an arrival (a new check replaces it). */
    @Synchronized
    fun release(uuid: UUID) {
        reservedAt.remove(uuid)
    }

    /** Whether [uuid] held a valid reservation; it is used up either way. */
    @Synchronized
    fun consume(uuid: UUID): Boolean {
        val at = reservedAt.remove(uuid) ?: return false
        return clock() - at <= validity.inWholeMilliseconds
    }

    /** Reservations still valid. */
    @Synchronized
    fun pending(): Int {
        purge()
        return reservedAt.size
    }

    private fun purge() {
        val now = clock()
        reservedAt.values.removeIf { now - it > validity.inWholeMilliseconds }
    }
}
