package dev.slne.surf.core.core.client.player

import dev.slne.surf.core.core.common.player.PlayerSession
import dev.slne.surf.core.core.common.player.PlayerSessionService
import it.unimi.dsi.fastutil.objects.Object2IntMap
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap
import java.util.*
import java.util.concurrent.ConcurrentHashMap

/** A [PlayerSessionService] in memory, with the same compare-and-set semantics as the Redis one. */
class InMemoryPlayerSessionService : PlayerSessionService {
    private val map = ConcurrentHashMap<UUID, PlayerSession>()

    override val sessions: Collection<PlayerSession> get() = map.values.toList()
    override fun find(uuid: UUID) = map[uuid]
    override fun findByName(name: String) = map.values.firstOrNull { it.name.equals(name, ignoreCase = true) }
    override suspend fun findRemote(uuid: UUID) = map[uuid]
    override suspend fun put(session: PlayerSession): PlayerSession? = map.put(session.uuid, session)
    override suspend fun putIfAbsent(session: PlayerSession): PlayerSession? = map.putIfAbsent(session.uuid, session)

    override suspend fun replace(expected: PlayerSession, updated: PlayerSession) =
        map.replace(expected.uuid, expected, updated)

    override suspend fun remove(session: PlayerSession) = map.remove(session.uuid, session)

    override fun countsByServer(): Object2IntMap<String> = Object2IntOpenHashMap<String>().apply {
        map.values.mapNotNull { it.currentServerName }.forEach { addTo(it, 1) }
    }

    override fun countsByProxy(): Object2IntMap<String> = Object2IntOpenHashMap<String>().apply {
        map.values.mapNotNull { it.currentProxyName }.forEach { addTo(it, 1) }
    }
}
