package dev.slne.surf.core.core.client.playtime.session

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.playtime.session.PlaytimeSession
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.playtime.afk.AfkService
import dev.slne.surf.core.core.client.playtime.afk.AfkTracker
import dev.slne.surf.core.core.client.playtime.service.PayCheckService
import dev.slne.surf.core.core.client.playtime.service.PlaytimeService
import dev.slne.surf.core.core.client.playtime.service.PlaytimeStreakService
import dev.slne.surf.core.core.client.playtime.streak.LoginStreak
import dev.slne.surf.core.core.client.util.retryWithBackoff
import dev.slne.surf.core.core.client.util.shouldLogRetryFailure
import dev.slne.surf.core.core.common.playtime.rpc.LoginStreakUpdate
import java.time.LocalDateTime
import java.util.*
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import net.kyori.adventure.audience.Audience

private val log = logger()

/**
 * Starts tracking the playtime and afk state of a player that just joined this server.
 */
fun startPlaytimeSession(playerUuid: UUID) {
    PlayerSessionEpochs.begin(playerUuid)
    AfkTracker.track(playerUuid)

    PlaytimeService.cacheSession(newPlaytimeSession(playerUuid, LocalDateTime.now()))
}

/**
 * A new session of [playerUuid] on this server, starting at [now].
 */
fun newPlaytimeSession(playerUuid: UUID, now: LocalDateTime) = PlaytimeSession(
    playerUuid = playerUuid,
    sessionId = UUID.randomUUID(),
    // The stable server name, not the display name (SPV-04).
    server = SurfCoreApi.getCurrentServerName(),
    category = SurfCoreApi.getCurrentServerCategory(),
    startTime = now,
    endTime = now,
)

/**
 * Loads the paycheck state of a joining player and advances their login streak. Both are retried
 * independently (with a growing delay, at most 30 s) for as long as the player stays on this
 * server, so a failure of one (e.g. the microservice restarting) neither skips the other nor loses
 * the day of the streak or the paychecks of the session.
 */
suspend fun handlePlaytimeJoin(playerUuid: UUID, audience: Audience): Unit = coroutineScope {
    val epoch = PlayerSessionEpochs.current(playerUuid) ?: return@coroutineScope
    val stillOnServer = { PlayerSessionEpochs.current(playerUuid) == epoch }

    launch {
        retryWithBackoff(
            attempts = Int.MAX_VALUE,
            keepTrying = stillOnServer,
            onFailure = { attempt, e -> logJoinFailure("paycheck state", playerUuid, attempt, e) }
        ) {
            PayCheckService.loadPayoutState(playerUuid)
        }
    }

    launch {
        val update = retryWithBackoff(
            attempts = Int.MAX_VALUE,
            keepTrying = stillOnServer,
            onFailure = { attempt, e -> logJoinFailure("login streak", playerUuid, attempt, e) }
        ) {
            PlaytimeStreakService.updateLoginStreak(playerUuid)
        } ?: return@launch
        val streak = update.streak

        cacheStreakIfStillOnServer(
            playerUuid,
            epoch,
            LoginStreak(streak.currentLoginStreak, streak.longestLoginStreak)
        )

        if (update is LoginStreakUpdate.Created) {
            audience.sendMessage(
                SurfTranslations.translate(playerUuid, "playtime.streak.created", "days" to streak.currentLoginStreak)
            )
        }
    }
}

private fun logJoinFailure(what: String, playerUuid: UUID, attempt: Int, error: Exception) {
    if (!shouldLogRetryFailure(attempt)) return

    log.atWarning().log(
        "Could not load the %s of %s (attempt %d): %s", what, playerUuid, attempt, error.toString()
    )
}

/**
 * Drops the per-player caches and the afk tracking of a player that left this server.
 */
fun invalidatePlaytimeCaches(playerUuid: UUID) {
    AfkTracker.forget(playerUuid)

    PlayerSessionEpochs.end(playerUuid) {
        AfkService.changeState(playerUuid, false)
        PayCheckService.invalidateCache(playerUuid)
        PlaytimeStreakService.invalidateCache(playerUuid)
    }
}

/**
 * Closes and persists every active session of a player that left this server. A session whose save
 * fails stays in memory and is saved by the next flush.
 */
suspend fun endPlaytimeSessions(playerUuid: UUID) {
    val sessions = PlaytimeService.activeSessionsOf(playerUuid)

    val now = LocalDateTime.now()
    sessions.forEach { PlaytimeService.endSession(it, now) }
    sessions.forEach { PlaytimeService.saveEndedSession(it) }
}

private fun cacheStreakIfStillOnServer(playerUuid: UUID, epoch: Long?, streak: LoginStreak) {
    PlayerSessionEpochs.ifCurrent(playerUuid, epoch) {
        PlaytimeStreakService.cacheStreak(playerUuid, streak)
    }
}
