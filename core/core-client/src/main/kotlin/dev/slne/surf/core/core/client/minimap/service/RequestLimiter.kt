package dev.slne.surf.core.core.client.minimap.service

import java.util.*
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Limits how often requests a client sends on a map mod channel are answered: at most [burst] answers per player
 * and channel within each [window]. A real client asks a few times when it joins or changes worlds, which the
 * burst allows; a modified client flooding a channel only gets the first answers of each window.
 *
 * @param nanoTime the clock, replaceable in tests
 */
class RequestLimiter(
    private val burst: Int = 4,
    private val window: Duration = 1.seconds,
    private val nanoTime: () -> Long = System::nanoTime,
) {
    init {
        require(burst > 0) { "burst must be positive but was $burst" }
        require(window.isPositive()) { "window must be positive but was $window" }
    }

    private class Window(val start: Long, val count: Int)

    private val windows = ConcurrentHashMap<UUID, ConcurrentHashMap<String, Window>>()

    /**
     * Whether the request of [playerUuid] on [channel] may be answered; counts it if so.
     */
    fun tryAcquire(playerUuid: UUID, channel: String): Boolean {
        val now = nanoTime()
        var allowed = false

        windows.computeIfAbsent(playerUuid) { ConcurrentHashMap() }.compute(channel) { _, current ->
            when {
                current == null || now - current.start >= window.inWholeNanoseconds -> {
                    allowed = true
                    Window(now, 1)
                }

                current.count < burst -> {
                    allowed = true
                    Window(current.start, current.count + 1)
                }

                else -> current
            }
        }

        return allowed
    }

    /** Drops what was counted for [playerUuid], because they left. */
    fun forget(playerUuid: UUID) {
        windows.remove(playerUuid)
    }
}
