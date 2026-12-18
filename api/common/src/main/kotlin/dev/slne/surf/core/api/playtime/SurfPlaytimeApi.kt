package dev.slne.surf.core.api.playtime

import dev.slne.surf.core.api.feature.requiredFeatureService
import dev.slne.surf.core.api.playtime.event.AfkStateChangeEvent
import dev.slne.surf.core.api.playtime.session.PlaytimeFilter
import dev.slne.surf.core.api.playtime.session.PlaytimeSession
import dev.slne.surf.core.api.playtime.session.PlaytimeStreak
import it.unimi.dsi.fastutil.objects.Object2LongMap
import it.unimi.dsi.fastutil.objects.ObjectSet
import java.util.*

private val instance = requiredFeatureService<SurfPlaytimeApi>("playtime")

/**
 * Playtime of the players, tracked per server session.
 *
 * Changes of the afk state are published as [AfkStateChangeEvent].
 */
public interface SurfPlaytimeApi {
    /** The session [playerUuid] currently has on this server, or `null` if they are not online. */
    public fun getCurrentPlaytimeSession(playerUuid: UUID): PlaytimeSession?

    /** Whether [playerUuid] is afk on this server. */
    public fun isPlayerAfk(playerUuid: UUID): Boolean

    /**
     * The playtime of [playerUuid] on the server whose stable name ([dev.slne.surf.core.api.server.CommonSurfServer.name])
     * is [server] in seconds, including the running session. Until 3.0 this was the display name;
     * stored sessions are mapped to the name when their server registers again.
     */
    public suspend fun getPlaytimeByServer(playerUuid: UUID, server: String): Long

    /** The playtime of [playerUuid] in [category] in seconds, including the running session. */
    public suspend fun getPlaytimeByCategory(playerUuid: UUID, category: String): Long

    /** The playtime of [playerUuid] in seconds, including the running session. */
    public suspend fun getTotalPlaytime(playerUuid: UUID): Long

    /** The stored sessions of [playerUuid] together with the running session. */
    public suspend fun getAllPlaytimeSessions(playerUuid: UUID): ObjectSet<PlaytimeSession>

    /**
     * Sums the stored playtime in seconds per player of all sessions matching [filter].
     *
     * Only the part of a session inside the window of [filter] is counted. Sessions that are
     * still running are included as far as they have been saved, which happens periodically
     * and when a player leaves a server. Players without matching playtime are not contained.
     */
    public suspend fun getPlaytimePerPlayer(filter: PlaytimeFilter): Object2LongMap<UUID>

    /** The stored login streak of [playerUuid], or `null` if none has been stored yet. */
    public suspend fun getLoginStreak(playerUuid: UUID): PlaytimeStreak?

    public companion object : SurfPlaytimeApi by instance {
        public val INSTANCE: SurfPlaytimeApi get() = instance
    }
}
