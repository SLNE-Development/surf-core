package dev.slne.surf.core.core.client.playtime.service

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.feature.SurfFeatures
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.client.playtime.config.playtimeConfig
import dev.slne.surf.core.core.client.playtime.paycheck.PayCheckPayout
import dev.slne.surf.core.core.client.playtime.paycheck.PayoutOutcome
import dev.slne.surf.core.core.client.playtime.platform.PlaytimePlatform
import dev.slne.surf.core.core.client.playtime.rpc.playtimeRpcService
import dev.slne.surf.core.core.client.playtime.session.PlayerSessionEpochs
import dev.slne.surf.core.core.client.transaction.TransactionClient
import dev.slne.surf.core.core.common.playtime.payout.PlaytimePayoutKind
import dev.slne.surf.core.core.common.playtime.payout.PlaytimePayouts
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException

private val log = logger()

/** How long a payout waits after a failed attempt (microservice unreachable) before the next. */
private val RETRY_DELAY = 30.seconds

/** How long a misconfigured payout (feature off, unknown currency) waits before the next attempt. */
private val MISCONFIGURED_RETRY_DELAY = 10.minutes

/**
 * Counts the playtime of the players on this server and pays out paychecks and event coins
 * whenever a configured interval is reached.
 *
 * The microservice stores per player, server and [PlaytimePayoutKind] up to which playtime the
 * player was paid (see [PlaytimePayouts]); a payout claims its interval there before paying, so a
 * rejoin or server switch cannot pay the same interval twice. Counting ([increasePlaytime], every
 * second) never waits for the microservice: due payouts run in their own coroutine, at most one per
 * player and kind at a time, and a payout whose claim could not be made is tried again later.
 *
 * Payouts need the transaction feature; they are skipped (and logged) on servers where it is
 * switched off.
 */
object PayCheckService {
    private val states = ConcurrentHashMap<UUID, PayoutState>()

    /**
     * Adds [amount] seconds to the counter of [playerUuid] and starts the payouts that became due.
     * Does nothing for players not tracked on this server.
     */
    fun increasePlaytime(playerUuid: UUID, amount: Long) {
        val state = stateOf(playerUuid) ?: return
        val playtime = state.counter.addAndGet(amount)
        val marks = state.marks ?: return // not loaded yet: nothing is paid before

        for ((kind, intervalSeconds) in enabledIntervals()) {
            val mark = marks[kind] ?: continue
            val boundary = PlaytimePayouts.dueBoundary(playtime, mark, intervalSeconds) ?: continue

            if (!state.tryStart(kind)) continue

            PlaytimePlatform.launchAsync {
                payout(playerUuid, state, kind, boundary)
            }
        }
    }

    /**
     * Loads the stored playtime of [playerUuid] on this server and their paid-out marks (storing
     * the initial marks of payout kinds they have none for yet), and adds the playtime to their
     * counter. Until this succeeded nothing is paid out. Throws if the microservice cannot be
     * reached; the caller retries.
     */
    suspend fun loadPayoutState(playerUuid: UUID) {
        val epoch = PlayerSessionEpochs.current(playerUuid) ?: return
        val intervals = enabledIntervals()
        if (intervals.isEmpty()) return

        val server = SurfServer.current().displayName
        val stored = PlaytimeService.loadPlaytimeSeconds(
            playerUuid,
            server = server,
            // the running session may already be saved by a flush; it is counted live
            excludedSessionId = PlaytimeService.currentSession(playerUuid)?.sessionId
        )
        val marks = playtimeRpcService.createMissingPayoutMarks(
            playerUuid,
            server,
            intervals.mapValues { (_, intervalSeconds) -> PlaytimePayouts.initialMark(stored, intervalSeconds) }
        )

        PlayerSessionEpochs.ifCurrent(playerUuid, epoch) {
            val state = states.computeIfAbsent(playerUuid) { PayoutState() }
            if (state.marks == null) {
                state.counter.addAndGet(stored)
                state.marks = ConcurrentHashMap(marks)
            }
        }
    }

    fun invalidateCache(playerUuid: UUID) {
        states.remove(playerUuid)
    }

    private fun enabledIntervals(): Map<PlaytimePayoutKind, Long> {
        val config = playtimeConfig
        val intervals = EnumMap<PlaytimePayoutKind, Long>(PlaytimePayoutKind::class.java)

        if (config.paycheck.enabled) {
            intervals[PlaytimePayoutKind.PAYCHECK] = PlaytimePayouts.intervalSeconds(config.paycheck.intervalMinutes)
        }
        if (config.eventCoinPayout.enabled) {
            intervals[PlaytimePayoutKind.EVENT_COIN] =
                PlaytimePayouts.intervalSeconds(config.eventCoinPayout.intervalMinutes)
        }

        return intervals
    }

    private suspend fun payout(playerUuid: UUID, state: PayoutState, kind: PlaytimePayoutKind, boundary: Long) {
        var claimed = false

        try {
            if (!SurfFeatures.isEnabled(TransactionClient.FEATURE)) {
                log.atSevere()
                    .log("Cannot pay %s to %s: the transaction feature is off on this server", kind, playerUuid)
                state.retryLater(kind, MISCONFIGURED_RETRY_DELAY)
                return
            }

            val audience = PlaytimePlatform.onlinePlayer(playerUuid) ?: return
            val server = SurfServer.current().displayName
            val claim: suspend () -> Boolean = {
                playtimeRpcService.claimPayout(playerUuid, server, kind, boundary).also { moved ->
                    claimed = moved
                    // paid now or before: either way this boundary is done
                    state.marks?.merge(kind, boundary, ::maxOf)
                }
            }

            val outcome = when (kind) {
                PlaytimePayoutKind.PAYCHECK -> PayCheckPayout.give(playerUuid, audience, claim)
                PlaytimePayoutKind.EVENT_COIN -> PayCheckPayout.giveEventCoinPayout(playerUuid, audience, claim)
            }

            if (outcome == PayoutOutcome.NOT_CONFIGURED) {
                log.atSevere().log(
                    "Cannot pay %s to %s: the currency '%s' does not exist",
                    kind, playerUuid, playtimeConfig.eventCoinPayout.currencyName
                )
                state.retryLater(kind, MISCONFIGURED_RETRY_DELAY)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (claimed) {
                // The interval is claimed; whether the deposit went through is unknown, so it is
                // not paid again.
                log.atSevere().withCause(e)
                    .log("Paying %s to %s for %d s of playtime failed after claiming it", kind, playerUuid, boundary)
            } else {
                log.atWarning().log(
                    "Could not pay %s to %s, retrying in %s: %s", kind, playerUuid, RETRY_DELAY, e.toString()
                )
                state.retryLater(kind, RETRY_DELAY)
            }
        } finally {
            state.finish(kind)
        }
    }

    private fun stateOf(playerUuid: UUID): PayoutState? {
        states[playerUuid]?.let { return it }

        var state: PayoutState? = null
        PlayerSessionEpochs.ifTracked(playerUuid) {
            state = states.computeIfAbsent(playerUuid) { PayoutState() }
        }
        return state
    }
}

/**
 * The payout state of one player on this server: the counted playtime, the paid-out marks
 * (`null` until loaded) and which payouts are running or waiting for a retry.
 */
internal class PayoutState {
    val counter = AtomicLong()

    @Volatile
    var marks: ConcurrentHashMap<PlaytimePayoutKind, Long>? = null

    private val running: MutableSet<PlaytimePayoutKind> = ConcurrentHashMap.newKeySet()
    private val retryAtNanos = ConcurrentHashMap<PlaytimePayoutKind, Long>()

    /** Marks a payout of [kind] as running; `false` if one runs already or its retry delay lasts. */
    fun tryStart(kind: PlaytimePayoutKind, nowNanos: Long = System.nanoTime()): Boolean {
        val retryAt = retryAtNanos[kind]
        if (retryAt != null && nowNanos - retryAt < 0) return false

        return running.add(kind)
    }

    fun retryLater(kind: PlaytimePayoutKind, delay: Duration, nowNanos: Long = System.nanoTime()) {
        retryAtNanos[kind] = nowNanos + delay.inWholeNanoseconds
    }

    fun finish(kind: PlaytimePayoutKind) {
        running.remove(kind)
    }
}
