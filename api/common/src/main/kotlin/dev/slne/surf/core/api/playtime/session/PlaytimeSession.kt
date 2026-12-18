package dev.slne.surf.core.api.playtime.session

import dev.slne.surf.api.core.serializer.java.datetime.datetime.ldt.SerializableLocalDateTime
import dev.slne.surf.api.core.serializer.java.uuid.SerializableUUID
import java.time.Duration
import kotlinx.serialization.Serializable
import dev.slne.surf.core.api.InternalSurfCoreApi
import kotlin.time.toKotlinDuration

/**
 * One playtime session of a player on one server.
 *
 * @property server the stable name of the server (`CommonSurfServer.name`; before 3.4 the display
 *   name). Resolve the display name with `SurfCoreApi.knownServer(server)`. Sessions of a display
 *   name no server registered with since 3.4 still carry that display name.
 * @property category the server's group (category) at the time
 *
 * A running session is the same object while it runs: surf-core moves its [endTime] every second.
 * Identity is the [sessionId] (`equals`/`hashCode` ignore the moving end), so a session stays
 * findable in sets. Plugins cannot change [endTime]. The `@Serializable` form is surf-core's wire
 * format and not part of the API's compatibility promise.
 */
@Serializable
public data class PlaytimeSession(
    val playerUuid: SerializableUUID,
    val sessionId: SerializableUUID,
    val server: String,
    val category: String,
    val startTime: SerializableLocalDateTime,
    @set:InternalSurfCoreApi @Volatile var endTime: SerializableLocalDateTime,
) {
    /** The length of the session so far, in seconds. */
    val durationSeconds: Long get() = Duration.between(startTime, endTime).seconds

    /** The length of the session so far. */
    val duration: kotlin.time.Duration get() = Duration.between(startTime, endTime).toKotlinDuration()

    override fun equals(other: Any?): Boolean = this === other || other is PlaytimeSession && other.sessionId == sessionId

    override fun hashCode(): Int = sessionId.hashCode()
}
