package dev.slne.surf.core.api.playtime

import dev.slne.surf.core.api.playtime.session.PlaytimeSession
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.api.server.KnownSurfServer
import dev.slne.surf.core.api.playtime.session.PlaytimeStreak
import it.unimi.dsi.fastutil.objects.ObjectSet
import java.util.*
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Playtime, sessions, streaks and AFK state of a single player. See [SurfPlaytimeApi]. */
public interface PlaytimeCapability {
    public val uuid: UUID

    /** Whether this player is afk on this server. */
    public val isAfk: Boolean get() = SurfPlaytimeApi.isPlayerAfk(uuid)

    /** The session this player currently has on this server, or `null` if they are not online. */
    public fun playtimeSession(): PlaytimeSession? = SurfPlaytimeApi.getCurrentPlaytimeSession(uuid)

    /** The playtime of this player, including the running session (whole seconds). */
    public suspend fun totalPlaytime(): Duration = SurfPlaytimeApi.getTotalPlaytime(uuid).seconds

    /**
     * The playtime of this player on the server whose stable name is [serverName] (not its display
     * name, since 3.1), including the running session.
     */
    public suspend fun playtimeOnServer(serverName: String): Duration =
        SurfPlaytimeApi.getPlaytimeByServer(uuid, serverName).seconds

    /** The playtime of this player on [server], including the running session. */
    public suspend fun playtimeOnServer(server: CommonSurfServer): Duration = playtimeOnServer(server.name)

    /** The playtime of this player on [server] (running or not). */
    public suspend fun playtimeOnServer(server: KnownSurfServer): Duration = playtimeOnServer(server.name)

    /** The playtime of this player in [category], including the running session. */
    public suspend fun playtimeInCategory(category: String): Duration =
        SurfPlaytimeApi.getPlaytimeByCategory(uuid, category).seconds

    /** The stored sessions of this player together with the running session. */
    public suspend fun playtimeSessions(): ObjectSet<PlaytimeSession> =
        SurfPlaytimeApi.getAllPlaytimeSessions(uuid)

    /** The stored login streak of this player, or `null` if none has been stored yet. */
    public suspend fun loginStreak(): PlaytimeStreak? = SurfPlaytimeApi.getLoginStreak(uuid)
}
