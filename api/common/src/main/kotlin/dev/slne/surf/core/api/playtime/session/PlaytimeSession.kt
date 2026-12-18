package dev.slne.surf.core.api.playtime.session

import dev.slne.surf.api.core.serializer.java.datetime.datetime.ldt.SerializableLocalDateTime
import dev.slne.surf.api.core.serializer.java.uuid.SerializableUUID
import java.time.Duration
import kotlinx.serialization.Serializable

/**
 * One playtime session of a player on one server.
 *
 * @property server the stable name of the server (`CommonSurfServer.name`; until 3.0 the display
 *   name). Resolve the display name with `SurfCoreApi.knownServer(server)`. Sessions of a display
 *   name no server registered with since 3.1 still carry that display name.
 * @property category the server's group (category) at the time
 */
@Serializable
data class PlaytimeSession(
    val playerUuid: SerializableUUID,
    val sessionId: SerializableUUID,
    val server: String,
    val category: String,
    val startTime: SerializableLocalDateTime,
    @Volatile var endTime: SerializableLocalDateTime
) {
    val durationSeconds get() = Duration.between(startTime, endTime).seconds
}
