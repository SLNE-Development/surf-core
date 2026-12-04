package dev.slne.surf.core.core.client.playtime.service

import com.github.benmanes.caffeine.cache.Caffeine
import dev.slne.surf.core.api.playtime.session.PlaytimeStreak
import dev.slne.surf.core.api.playtime.session.PlaytimeStreakPause
import dev.slne.surf.core.core.client.playtime.rpc.playtimeRpcService
import dev.slne.surf.core.core.client.playtime.session.PlayerSessionEpochs
import dev.slne.surf.core.core.client.playtime.streak.LoginStreak
import dev.slne.surf.core.core.common.playtime.rpc.LoginStreakUpdate
import java.time.LocalDate
import java.util.*

private const val MAX_CACHED_STREAKS = 16_384L

/**
 * Login streaks and streak pauses, with a cache of the streaks of the players on this server
 * (dropped when they leave).
 */
object PlaytimeStreakService {
    private val streakCache = Caffeine.newBuilder()
        .maximumSize(MAX_CACHED_STREAKS)
        .build<UUID, LoginStreak>()

    suspend fun loadPlaytimeStreak(playerUuid: UUID): PlaytimeStreak? =
        playtimeRpcService.findStreak(playerUuid)

    suspend fun calculatePlaytimeStreak(playerUuid: UUID): Int =
        playtimeRpcService.calculateStreak(playerUuid)

    /** Advances and stores the streak of [playerUuid] for a login today (the microservice's day). */
    suspend fun updateLoginStreak(playerUuid: UUID): LoginStreakUpdate =
        playtimeRpcService.updateLoginStreak(playerUuid)

    /**
     * Advances the streaks of the players playing on this server right now (not afk), so a player
     * who stays online across midnight gets the new day without rejoining, and refreshes their
     * cached streaks. One call for all of them; the microservice only writes the streaks whose day
     * changed.
     */
    suspend fun advanceStreaksOfPlayingPlayers() {
        val playing = PlaytimeService.activeSessionsView.mapTo(HashSet()) { it.playerUuid }
        if (playing.isEmpty()) return

        for ((playerUuid, update) in playtimeRpcService.updateLoginStreaks(playing)) {
            val streak = update.streak
            PlayerSessionEpochs.ifTracked(playerUuid) {
                cacheStreak(playerUuid, LoginStreak(streak.currentLoginStreak, streak.longestLoginStreak))
            }
        }
    }

    suspend fun recalculatePlaytimeStreak(playerUuid: UUID): PlaytimeStreak? =
        playtimeRpcService.recalculateStreak(playerUuid)

    suspend fun recalculateAllPlaytimeStreaks(): Int = playtimeRpcService.recalculateAllStreaks()

    suspend fun loadStreakPauses(): List<PlaytimeStreakPause> = playtimeRpcService.findStreakPauses()

    suspend fun createStreakPause(startDate: LocalDate, endDate: LocalDate): PlaytimeStreakPause =
        playtimeRpcService.createStreakPause(startDate, endDate)

    suspend fun deleteStreakPause(pauseId: Long): Boolean =
        playtimeRpcService.deleteStreakPause(pauseId)

    /**
     * The streak of [playerUuid]: cached for the players on this server, loaded otherwise. The
     * current streak is `0` once it expired (the last login lies before yesterday and no pause
     * bridges the gap). Only players tracked on this server are cached; everyone else is loaded
     * again on every call, so the value of a player elsewhere never goes stale.
     */
    suspend fun loadOrCalculateStreak(playerUuid: UUID): LoginStreak {
        getStreak(playerUuid)?.let { return it }

        val current = calculatePlaytimeStreak(playerUuid)
        val longest = loadPlaytimeStreak(playerUuid)?.longestLoginStreak ?: current
        val streak = LoginStreak(current, maxOf(current, longest))

        PlayerSessionEpochs.ifTracked(playerUuid) { cacheStreak(playerUuid, streak) }
        return streak
    }

    fun cacheStreak(playerUuid: UUID, streak: LoginStreak) {
        streakCache.put(playerUuid, streak)
    }

    fun getStreak(playerUuid: UUID): LoginStreak? = streakCache.getIfPresent(playerUuid)

    fun invalidateCache(playerUuid: UUID) {
        streakCache.invalidate(playerUuid)
    }
}
