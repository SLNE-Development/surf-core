package dev.slne.surf.core.paper.monitoring

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.exp

/**
 * TPS on Folia, where `Bukkit.getTPS()` and `getTickTimes()` are unsupported and the Paper API has
 * no region TPS. Every region that matters (the global region and the region of every online
 * player) [beat]s once per [BEAT_TICKS] of its own ticks; the time between two beats gives that
 * region's TPS. The lowest region is what players notice, so [sample] smooths the lowest value into
 * 1, 5 and 15 minute averages, like Paper's `getTPS()`.
 */
class RegionTpsSampler(private val nanoTime: () -> Long = System::nanoTime) {
    private val lastBeat = ConcurrentHashMap<Any, Long>()
    private val current = ConcurrentHashMap<Any, Double>()
    private val averages = DoubleArray(WINDOW_SECONDS.size) { MAX_TPS }

    /** Called by [region] every [BEAT_TICKS] ticks, on the thread that ticks it. */
    fun beat(region: Any) {
        val now = nanoTime()
        val previous = lastBeat.put(region, now) ?: return
        current[region] = tpsOver(now - previous)
    }

    /** How many regions (the global region and one per online player) are tracked. */
    fun tracked(): Int = lastBeat.size

    /** Stops tracking [region] (player left, task retired). */
    fun forget(region: Any) {
        lastBeat.remove(region)
        current.remove(region)
    }

    /**
     * The lowest TPS of all tracked regions right now. A region that has not beaten for longer
     * than its last interval counts with the time since its last beat, so a stalled region shows
     * up before it beats again.
     */
    fun lowest(): Double {
        val now = nanoTime()
        return current.entries.minOfOrNull { (region, tps) ->
            val sinceLastBeat = lastBeat[region]?.let { now - it } ?: 0L
            minOf(tps, tpsOver(sinceLastBeat))
        } ?: MAX_TPS
    }

    /** Folds [lowest] into the averages; [elapsedSeconds] since the previous call. */
    @Synchronized
    fun sample(elapsedSeconds: Double) {
        if (elapsedSeconds <= 0) return
        val value = lowest()
        WINDOW_SECONDS.forEachIndexed { index, window ->
            averages[index] += (1 - exp(-elapsedSeconds / window)) * (value - averages[index])
        }
    }

    /** The average over the window at [index] of [WINDOW_SECONDS] (1m, 5m, 15m). */
    @Synchronized
    fun average(index: Int): Double = averages[index]

    private fun tpsOver(nanos: Long): Double =
        if (nanos <= 0) MAX_TPS else (BEAT_TICKS * NANOS_PER_SECOND / nanos).coerceAtMost(MAX_TPS)

    companion object {
        const val BEAT_TICKS = 20L
        const val MAX_TPS = 20.0
        private const val NANOS_PER_SECOND = 1_000_000_000.0

        /** 1m, 5m, 15m: the windows of Paper's `getTPS()`. */
        val WINDOW_SECONDS = doubleArrayOf(60.0, 300.0, 900.0)
    }
}
