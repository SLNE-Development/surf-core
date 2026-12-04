package dev.slne.surf.core.core.client.clan.services

import com.github.benmanes.caffeine.cache.Caffeine
import com.sksamuel.aedile.core.expireAfterWrite
import java.util.*
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration

/**
 * The players this server recently found in no clan. Most players are clanless, and the clan cache
 * only keeps clans, so without this every nametag, tab entry and minimap refresh of a clanless
 * player would ask the microservice again.
 *
 * An entry is dropped when a clan change names the player ([forget], fed by
 * [dev.slne.surf.core.core.client.clan.redis.ClanChanges] on every server) and after [ttl] at the
 * latest, should such an event be lost. A lookup that was running while an entry was forgotten does
 * not store its (possibly outdated) "no clan" answer.
 */
internal class ClanlessCache(ttl: Duration, maximumSize: Long = 50_000) {
    private val clanless = Caffeine.newBuilder()
        .expireAfterWrite(ttl)
        .maximumSize(maximumSize)
        .build<UUID, Boolean>()

    /** Bumped by every [forget] and [clear], so a lookup that overlapped one does not cache. */
    private val generation = AtomicLong()

    fun isClanless(uuid: UUID): Boolean = clanless.getIfPresent(uuid) == true

    /** The clan of [uuid] from [loader], or `null` without calling it if [uuid] is known clanless. */
    suspend fun <T : Any> findOrLoad(uuid: UUID, loader: suspend () -> T?): T? {
        if (isClanless(uuid)) return null

        val startedAt = generation.get()
        val loaded = loader()

        if (loaded == null && generation.get() == startedAt) {
            clanless.put(uuid, true)
        }

        return loaded
    }

    fun forget(uuids: Collection<UUID>) {
        generation.incrementAndGet()
        clanless.invalidateAll(uuids)
    }

    fun clear() {
        generation.incrementAndGet()
        clanless.invalidateAll()
    }
}
