package dev.slne.surf.core.velocity.maintenance.redis.event

import dev.slne.surf.redis.event.RedisEvent
import kotlinx.serialization.Serializable

/**
 * A maintenance notice for every player of the network. It carries what happened, not a text: every
 * proxy renders it per player in their language (`maintenance.broadcast.*`).
 */
@Serializable
data class MaintenanceMessageRedisEvent(
    val type: Type,
    /** `null` for global maintenance, otherwise the server in maintenance. */
    val server: String? = null,
    /** Seconds until maintenance starts ([Type.COUNTDOWN]). */
    val seconds: Long = 0,
) : RedisEvent() {
    enum class Type {
        /** Maintenance starts in [seconds]. */
        COUNTDOWN,

        /** The countdown was cancelled. */
        CANCELLED,
    }
}
