package dev.slne.surf.core.core.client.playtime.afk

import dev.slne.surf.api.core.util.emptyObjectSet
import dev.slne.surf.core.api.playtime.event.AfkStateChangeEvent
import dev.slne.surf.core.api.playtime.session.PlaytimeSession
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.playtime.config.PlaytimeConfigManager
import dev.slne.surf.core.core.client.playtime.config.playtimeConfig
import dev.slne.surf.core.core.client.playtime.platform.PlaytimePlatform
import dev.slne.surf.core.core.client.playtime.service.PlaytimeService
import dev.slne.surf.core.core.client.playtime.session.newPlaytimeSession
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet
import java.time.LocalDateTime
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration.Companion.minutes

/**
 * The idle state of one tracked player.
 */
private class AfkState(@Volatile var lastActivityNanos: Long) {
    val afk = AtomicBoolean(false)
}

/**
 * Tracks how long each player has been idle and turns that into afk state changes.
 */
object AfkTracker {
    /** The afk time when the config is not loaded (tests); otherwise `afk.minutes` of the config. */
    private const val DEFAULT_AFK_MINUTES = 3L

    private val afkTimeNanos: Long
        get() {
            val minutes = if (PlaytimeConfigManager.isLoaded) playtimeConfig.afk.minutes else DEFAULT_AFK_MINUTES
            return minutes.coerceAtLeast(1).minutes.inWholeNanoseconds
        }

    private val states = ConcurrentHashMap<UUID, AfkState>()

    /**
     * Starts tracking [playerUuid] as active.
     */
    fun track(playerUuid: UUID) {
        states[playerUuid] = AfkState(System.nanoTime())

        AfkService.changeState(playerUuid, false)
    }

    /**
     * Stops tracking [playerUuid].
     */
    fun forget(playerUuid: UUID) {
        states.remove(playerUuid)
    }

    /**
     * Records activity of [playerUuid], bringing them back out of the afk state if needed.
     * Called by the platforms whenever a player looks around, chats, runs a command, clicks in an
     * inventory or interacts.
     */
    fun recordActivity(playerUuid: UUID) {
        if (markActive(playerUuid)) {
            applyState(playerUuid, false)
        }
    }

    /**
     * Moves every player that has been idle for long enough into the afk state.
     */
    fun checkIdlePlayers() {
        val now = System.nanoTime()

        for (uuid in idlePlayers(now)) {
            if (!markAfkIfStillIdle(uuid, now)) continue

            if (PlaytimePlatform.onlinePlayer(uuid) == null) {
                forget(uuid)
                continue
            }

            // The check runs on the scope PlaytimeTasks was started with (Paper: mccoroutine's plugin
            // scope, i.e. the global region; Minestom: the async scope); apply on the player's own
            // thread.
            PlaytimePlatform.runForPlayer(uuid) { applyState(uuid, true) }
        }
    }

    /**
     * Records activity of [playerUuid] and returns whether they were afk until now.
     */
    fun markActive(playerUuid: UUID): Boolean {
        val state = states[playerUuid] ?: return false

        state.lastActivityNanos = System.nanoTime()

        return state.afk.get() && state.afk.compareAndSet(true, false)
    }

    /**
     * Returns the players that have been idle long enough to be considered afk at [now].
     */
    @Suppress("JavaMapForEach")
    fun idlePlayers(now: Long): Set<UUID> {
        val afkTimeNanos = afkTimeNanos
        var idle: ObjectOpenHashSet<UUID>? = null

        states.forEach { uuid, state ->
            if (!state.afk.get() && now - state.lastActivityNanos >= afkTimeNanos) {
                (idle ?: ObjectOpenHashSet<UUID>().also { idle = it }).add(uuid)
            }
        }

        return idle ?: emptyObjectSet()
    }

    /**
     * Marks [playerUuid] as afk unless they became active again since [now] was taken, and
     * returns whether the state actually changed.
     */
    fun markAfkIfStillIdle(playerUuid: UUID, now: Long): Boolean {
        val state = states[playerUuid] ?: return false
        val afkTimeNanos = afkTimeNanos

        // Recheck — player may have moved by now
        if (now - state.lastActivityNanos < afkTimeNanos) return false
        if (!state.afk.compareAndSet(false, true)) return false

        // Activity may have been recorded between the recheck and the flag flip. Undo the
        // transition instead of sending a player that just moved into afk.
        if (now - state.lastActivityNanos < afkTimeNanos) {
            state.afk.compareAndSet(true, false)
            return false
        }

        return true
    }

    /**
     * Publishes the tracked afk state of [playerUuid]: updates their playtime session, fires an
     * [AfkStateChangeEvent] and tells them about the change.
     *
     * Returns `false` when the tracked state no longer matches [isAfk], which happens when the
     * state changed again since the change was scheduled.
     */
    fun applyState(playerUuid: UUID, isAfk: Boolean): Boolean {
        // Check that the state is still the same, as it may have changed since the task was scheduled
        val state = states[playerUuid] ?: return false
        if (state.afk.get() != isAfk) return false

        AfkService.changeState(playerUuid, isAfk)
        updatePlaytimeSession(playerUuid, isAfk)

        PlaytimePlatform.callAfkStateChangeEvent(AfkStateChangeEvent(playerUuid, isAfk))

        PlaytimePlatform.onlinePlayer(playerUuid)?.sendMessage(
            SurfTranslations.translate(playerUuid, if (isAfk) "playtime.afk.now-afk" else "playtime.afk.no-longer-afk")
        )

        return true
    }

    private fun updatePlaytimeSession(playerUuid: UUID, isAfk: Boolean) {
        val now = LocalDateTime.now()
        val activeSessions = PlaytimeService.activeSessionsOf(playerUuid)

        if (isAfk) {
            activeSessions.forEach { endSession(it, now) }
            return
        }

        if (activeSessions.isEmpty()) {
            PlaytimeService.cacheSession(newPlaytimeSession(playerUuid, now))
            return
        }

        // Clean up unexpected duplicate sessions, keep only the most recent one
        activeSessions
            .sortedByDescending { it.startTime }
            .drop(1)
            .forEach { endSession(it, now) }
    }

    private fun endSession(session: PlaytimeSession, now: LocalDateTime) {
        PlaytimeService.endSession(session, now)

        PlaytimePlatform.launchAsync {
            PlaytimeService.saveEndedSession(session)
        }
    }
}
