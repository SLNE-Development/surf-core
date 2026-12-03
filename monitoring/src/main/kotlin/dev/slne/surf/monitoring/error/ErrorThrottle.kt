package dev.slne.surf.monitoring.error

import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Cuts error storms per minute: at most [maxPerFingerprint] events per fingerprint, and at most
 * [maxPerPlayer] per fingerprint and player for the captures a player sees a code of
 * ([Capture.COMMAND], [Capture.CONNECTION]; a player can repeat those at will). A repeat that is
 * not sent gets the code of the first event of its window, so the code the player sees can still
 * be found.
 */
internal class ErrorThrottle(
    private val maxPerFingerprint: Int = 20,
    private val maxPerPlayer: Int = 5,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /** Whether to [send] the event, and the [code] to hand out for it. */
    data class Decision(val send: Boolean, val code: String)

    private val windows = ConcurrentHashMap<String, Window>()

    private class Window(val start: Long) {
        val count = AtomicInteger()
        val firstCode = AtomicReference<String>()
    }

    fun admit(capture: Capture, fingerprint: List<String>, player: UUID?, code: String): Decision {
        if (windows.size > 10_000) windows.clear()
        val now = clock()
        val playerFacing = capture == Capture.COMMAND || capture == Capture.CONNECTION
        val key = buildString {
            append(fingerprint.joinToString("|"))
            if (playerFacing) append("#").append(capture.id).append("#").append(player ?: "-")
        }
        val window = windows.compute(key) { _, existing ->
            if (existing == null || now - existing.start >= WINDOW_MILLIS) Window(now) else existing
        }!!
        window.firstCode.compareAndSet(null, code)

        val limit = if (playerFacing) maxPerPlayer else maxPerFingerprint
        if (window.count.incrementAndGet() <= limit) return Decision(true, code)
        return Decision(false, if (playerFacing) window.firstCode.get() else code)
    }

    private companion object {
        const val WINDOW_MILLIS = 60_000L
    }
}
