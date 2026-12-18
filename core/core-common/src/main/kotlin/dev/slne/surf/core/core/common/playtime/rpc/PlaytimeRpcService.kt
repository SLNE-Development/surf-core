package dev.slne.surf.core.core.common.playtime.rpc

import dev.slne.surf.core.api.playtime.session.PlaytimeFilter
import dev.slne.surf.core.api.playtime.session.PlaytimeSession
import dev.slne.surf.core.api.playtime.session.PlaytimeStreak
import dev.slne.surf.core.core.common.playtime.PlaytimeStreakPause
import dev.slne.surf.core.core.common.playtime.payout.PlaytimePayoutKind
import dev.slne.surf.core.core.common.playtime.payout.PlaytimePayouts
import dev.slne.surf.rabbitmq.api.rpc.RpcService
import java.time.LocalDate
import java.util.*

/**
 * Playtime sessions, login streaks and streak pauses stored by the microservice.
 *
 * The clients track the running sessions themselves and only persist them through [saveSession].
 */
@RpcService
interface PlaytimeRpcService {

    /**
     * Stores [session], replacing an earlier save of the same session. Sessions shorter than one
     * minute are not stored; returns whether [session] was stored.
     */
    suspend fun saveSession(session: PlaytimeSession): Boolean

    /**
     * [saveSession] for several sessions in one transaction (the periodic flush of a server);
     * returns how many were stored.
     */
    suspend fun saveSessions(sessions: List<PlaytimeSession>): Int

    /** Every stored session of [playerUuid]. */
    suspend fun findSessions(playerUuid: UUID): Set<PlaytimeSession>

    /**
     * The summed duration in seconds of the stored sessions of [playerUuid], only counting sessions
     * on [server] and in [category] where given, and leaving out the session [excludedSessionId]
     * (the running session the caller adds itself).
     */
    suspend fun findPlaytimeSeconds(
        playerUuid: UUID,
        server: String?,
        category: String?,
        excludedSessionId: UUID?
    ): Long

    /** See [dev.slne.surf.core.api.playtime.SurfPlaytimeApi.getPlaytimePerPlayer]. */
    suspend fun findPlaytimePerPlayer(filter: PlaytimeFilter): Map<UUID, Long>

    /**
     * The paid-out marks of [playerUuid] on [server] (see [PlaytimePayouts]). For every kind in
     * [initialMarks] that has no stored mark yet, the given mark is stored first; existing marks
     * are never changed. Returns the stored mark of every kind in [initialMarks].
     */
    suspend fun createMissingPayoutMarks(
        playerUuid: UUID,
        server: String,
        initialMarks: Map<PlaytimePayoutKind, Long>
    ): Map<PlaytimePayoutKind, Long>

    /**
     * Claims the payout of [kind] for [playerUuid] on [server] up to [boundarySeconds]: moves the
     * stored mark to [boundarySeconds] if it is below. Returns whether it moved, which means the
     * caller pays out; `false` if it was paid already (or no mark exists).
     */
    suspend fun claimPayout(
        playerUuid: UUID,
        server: String,
        kind: PlaytimePayoutKind,
        boundarySeconds: Long
    ): Boolean

    suspend fun findStreak(playerUuid: UUID): PlaytimeStreak?

    /**
     * The current login streak of [playerUuid] as of today, without storing anything: the stored
     * streak while it is still running (a login today would continue it), `0` once it expired; for
     * a player without a stored streak the one calculated from their sessions.
     */
    suspend fun calculateStreak(playerUuid: UUID): Int

    /**
     * Advances the stored login streak of [playerUuid] for a login today and stores it. The
     * microservice decides which day "today" is (its configured playtime zone), so servers with
     * different clocks cannot disagree.
     */
    suspend fun updateLoginStreak(playerUuid: UUID): LoginStreakUpdate

    /**
     * [updateLoginStreak] for several players at once, for the players who stay online across
     * midnight; returns the update of each.
     */
    suspend fun updateLoginStreaks(playerUuids: Set<UUID>): Map<UUID, LoginStreakUpdate>

    /**
     * Recalculates and stores the login streak of [playerUuid] as of their last login. Returns
     * `null` if [playerUuid] has no sessions.
     */
    suspend fun recalculateStreak(playerUuid: UUID): PlaytimeStreak?

    /** Recalculates and stores the login streaks of all players; returns their number. */
    suspend fun recalculateAllStreaks(): Int

    suspend fun findStreakPauses(): List<PlaytimeStreakPause>

    suspend fun createStreakPause(startDate: LocalDate, endDate: LocalDate): PlaytimeStreakPause

    /** Deletes the pause with [pauseId]; returns whether it existed. */
    suspend fun deleteStreakPause(pauseId: Long): Boolean
}
