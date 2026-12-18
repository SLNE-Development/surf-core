package dev.slne.surf.core.core.client.player

import com.google.auto.service.AutoService
import dev.slne.surf.api.core.util.mutableObject2IntMapOf
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.common.coreRedisKey
import dev.slne.surf.core.core.common.player.PlayerSession
import dev.slne.surf.core.core.common.player.PlayerSessionService
import it.unimi.dsi.fastutil.objects.Object2IntMap
import java.util.*

/** The sessions live in the synchronized map `surf-core:player:players` (uuid → [PlayerSession]). */
@AutoService(PlayerSessionService::class)
class PlayerSessionServiceImpl : PlayerSessionService {
    private val map = SurfCoreClient.redisApi.createSyncMap<UUID, PlayerSession>(coreRedisKey("player", "players"))

    override val sessions: Collection<PlayerSession> get() = map.snapshot().values

    override fun find(uuid: UUID): PlayerSession? = map[uuid]

    override fun findByName(name: String): PlayerSession? =
        map.snapshot().values.firstOrNull { it.name.equals(name, ignoreCase = true) }

    override suspend fun findRemote(uuid: UUID): PlayerSession? = map.getRemote(uuid)

    // putRemote swaps atomically in Redis and returns what Redis held (putAndAwait would return
    // only the local view's previous value)
    override suspend fun put(session: PlayerSession): PlayerSession? = map.putRemote(session.uuid, session)

    override suspend fun putIfAbsent(session: PlayerSession): PlayerSession? =
        map.putIfAbsentRemote(session.uuid, session)

    override suspend fun replace(expected: PlayerSession, updated: PlayerSession): Boolean {
        require(expected.uuid == updated.uuid) { "Cannot replace player ${expected.uuid} with ${updated.uuid}" }
        require(expected.sessionId == updated.sessionId) { "A session id must not change through replace" }
        return map.replaceIfEqualsAndAwait(expected.uuid, expected, updated)
    }

    override suspend fun remove(session: PlayerSession): Boolean =
        map.removeIfEqualsAndAwait(session.uuid, session)

    override fun countsByServer(): Object2IntMap<String> = countBy { it.currentServerName }
    override fun countsByProxy(): Object2IntMap<String> = countBy { it.currentProxyName }

    private inline fun countBy(selector: (PlayerSession) -> String?): Object2IntMap<String> {
        val counts = mutableObject2IntMapOf<String>()
        for (session in map.snapshot().values) {
            val key = selector(session) ?: continue
            counts.addTo(key, 1)
        }
        return counts
    }
}
