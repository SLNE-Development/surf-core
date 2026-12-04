package dev.slne.surf.core.core.client.profile.menu.friends

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import dev.slne.surf.api.core.util.logger
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The skins of the player heads in the friends menus, looked up (at Mojang, through the platform) before a menu
 * opens and kept for a while.
 *
 * A lookup runs in [scope], detached from the menu that asked for it: the menu waits at most [timeout] for it,
 * even if the lookup itself blocks on the network and cannot be cancelled, and a lookup that finishes later still
 * fills the cache. Concurrent menus share one lookup per player. Players without a skin, and lookups that failed or
 * did not finish within [timeout], are remembered for [missTtl], so a rate-limited or unreachable Mojang is not asked
 * again on every opening.
 */
class SkinLookups<T : Any>(
    private val timeout: Duration = 5.seconds,
    hitTtl: Duration = 30.minutes,
    missTtl: Duration = 5.minutes,
    maximumSize: Long = 2_000,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val log = logger()

    private val found: Cache<UUID, T> = Caffeine.newBuilder()
        .maximumSize(maximumSize)
        .expireAfterWrite(hitTtl.toJavaDuration())
        .build()

    private val missing: Cache<UUID, Boolean> = Caffeine.newBuilder()
        .maximumSize(maximumSize)
        .expireAfterWrite(missTtl.toJavaDuration())
        .build()

    private val inFlight = ConcurrentHashMap<UUID, Deferred<T?>>()

    /** The skin of [uuid] if it was found and is still cached. */
    fun cached(uuid: UUID): T? = found.getIfPresent(uuid)

    /** Caches [value] as the skin of [uuid], for skins known without a lookup (online players). */
    fun put(uuid: UUID, value: T) {
        found.put(uuid, value)
        missing.invalidate(uuid)
    }

    /**
     * Looks up the skins of [players] that are neither cached nor remembered as missing, in parallel, with [fetch];
     * returns once all of them are in, or after [timeout] at the latest.
     */
    suspend fun preload(players: Collection<UUID>, fetch: suspend (UUID) -> T?) {
        coroutineScope {
            players.filter { found.getIfPresent(it) == null && missing.getIfPresent(it) == null }
                .map { uuid ->
                    async {
                        val lookup = lookup(uuid, fetch)
                        withTimeoutOrNull(timeout) { lookup.await() } ?: missing.put(uuid, true)
                    }
                }
                .awaitAll()
        }
    }

    private fun lookup(uuid: UUID, fetch: suspend (UUID) -> T?): Deferred<T?> {
        inFlight[uuid]?.let { return it }

        val created = scope.async(start = CoroutineStart.LAZY) { load(uuid, fetch) }
        inFlight.putIfAbsent(uuid, created)?.let { running ->
            created.cancel()
            return running
        }

        created.invokeOnCompletion { inFlight.remove(uuid, created) }
        created.start()
        return created
    }

    private suspend fun load(uuid: UUID, fetch: suspend (UUID) -> T?): T? {
        val value = try {
            fetch(uuid)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (exception: Exception) {
            log.atFine().withCause(exception).log("Failed to look up the skin of %s", uuid)
            null
        }

        if (value == null) missing.put(uuid, true) else put(uuid, value)
        return value
    }
}
