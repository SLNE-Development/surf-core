package dev.slne.surf.core.core.client.player

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.core.client.player.rpc.playerRpcService
import it.unimi.dsi.fastutil.objects.ObjectArrayList
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.*

/**
 * The last known names of every player that ever joined, sorted case-insensitively, for name
 * suggestions of commands that accept offline players. Refreshed from the microservice every few
 * minutes; reads never suspend. Formerly surf-core's `OfflinePlayerNameCache`.
 */
object KnownPlayerNames {
    private val log = logger()
    private val REFRESH_INTERVAL = 5.minutes

    @Volatile
    private var sortedNames: List<String> = emptyList()

    suspend fun refresh() {
        sortedNames = playerRpcService.findKnownNames().sortedWith(String.CASE_INSENSITIVE_ORDER)
    }

    /** Names starting with [prefix], case-insensitively, in sorted order and capped at [limit]. */
    fun findByPrefix(prefix: String, limit: Int = Int.MAX_VALUE): List<String> {
        if (limit <= 0) return emptyList()

        val snapshot = sortedNames

        var lo = 0
        var hi = snapshot.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (String.CASE_INSENSITIVE_ORDER.compare(snapshot[mid], prefix) < 0) {
                lo = mid + 1
            } else {
                hi = mid
            }
        }

        val matches = ObjectArrayList<String>(minOf(limit, snapshot.size - lo).coerceAtLeast(0))
        var i = lo
        while (i < snapshot.size && matches.size < limit) {
            val candidate = snapshot[i]
            if (!candidate.startsWith(prefix, ignoreCase = true)) break
            matches.add(candidate)
            i++
        }

        return matches
    }

    fun startPulling(scope: CoroutineScope) = scope.launch(Dispatchers.IO) {
        while (isActive) {
            try {
                refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.atFine().log("Failed to refresh the known player names: %s", e.message)
            }
            delay(REFRESH_INTERVAL)
        }
    }
}
