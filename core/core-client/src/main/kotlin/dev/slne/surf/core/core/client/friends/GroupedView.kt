package dev.slne.surf.core.core.client.friends

import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * The elements of a synchronized list grouped by [key], rebuilt from [snapshot] only when the list
 * changed ([invalidate], called from the list's change listener) instead of copying and scanning
 * the whole list on every read.
 *
 * surf-redis does not report every change to listeners (replacing the local view with the Redis
 * state, e.g. after a resync, notifies nobody), so a view also rebuilds once it is older than
 * [maxAge]. Reads never block each other; a rebuild that overlaps a change is rebuilt again on the
 * next read.
 */
class GroupedView<T : Any, K : Any>(
    private val snapshot: () -> List<T>,
    private val key: (T) -> K,
    private val maxAge: Duration = 5.seconds,
    private val nanoTime: () -> Long = System::nanoTime,
) {
    private class Groups<K, T>(val version: Long, val builtAt: Long, val byKey: Map<K, List<T>>)

    private val version = AtomicLong()

    @Volatile
    private var groups: Groups<K, T>? = null

    /** Marks the view outdated; the next read rebuilds it. */
    fun invalidate() {
        version.incrementAndGet()
    }

    /** The elements whose key is [key], in list order. */
    operator fun get(key: K): List<T> = current().byKey[key].orEmpty()

    private fun current(): Groups<K, T> {
        val cached = groups
        val now = nanoTime()

        if (cached != null && cached.version == version.get() && now - cached.builtAt < maxAge.inWholeNanoseconds) {
            return cached
        }

        // Read before the snapshot: a change during the rebuild leaves the result outdated.
        val builtVersion = version.get()
        val rebuilt = Groups(builtVersion, now, snapshot().groupBy(key))
        groups = rebuilt
        return rebuilt
    }
}
