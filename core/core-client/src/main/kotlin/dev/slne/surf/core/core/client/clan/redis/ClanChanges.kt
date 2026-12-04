package dev.slne.surf.core.core.client.clan.redis

import dev.slne.surf.api.core.serializer.java.uuid.SerializableUUID
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.clan.services.ClientClanService
import dev.slne.surf.redis.event.OnRedisEvent
import dev.slne.surf.redis.event.RedisEvent
import java.util.*
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.serialization.Serializable

/**
 * Tells every server that the clan of [players], or how their clan tag is shown, changed: a clan
 * was created, deleted or updated, or gained or lost a member. Published after the write and the
 * cache invalidation, so a server that reacts reads the new state.
 *
 * [players] holds everyone affected, including members who left or were removed and the former
 * members of a deleted clan, since receivers cannot load a clan that no longer exists.
 */
@Serializable
data class ClanChangedRedisEvent(val players: List<SerializableUUID>) : RedisEvent()

/**
 * The network-wide clan changes, published by the server that wrote them and handled by every
 * server (the publisher included): each drops what it cached about the affected players and
 * tells [onPlayersChanged] listeners (nametag and tab list re-render those players).
 *
 * The public [dev.slne.surf.core.api.clan.SurfClanApi] listeners stay local to the server that ran
 * the change; this is the way changes reach the other servers.
 */
object ClanChanges {
    private val listeners = CopyOnWriteArrayList<(Collection<UUID>) -> Unit>()

    /** Calls [listener] on this server whenever a clan change affects players anywhere. */
    fun onPlayersChanged(listener: (Collection<UUID>) -> Unit) {
        listeners += listener
    }

    /** Publishes that a clan change affected [players]; nothing for an empty collection. */
    suspend fun publish(players: Collection<UUID>) {
        if (players.isEmpty()) return

        // This server must not wait for its own event to stop treating them as clanless.
        ClientClanService.forgetClanless(players)
        SurfCoreClient.redisApi.publishEvent(ClanChangedRedisEvent(players.distinct())).await()
    }

    @OnRedisEvent
    fun onClanChanged(event: ClanChangedRedisEvent) {
        ClientClanService.forgetClanless(event.players)

        for (listener in listeners) {
            listener(event.players)
        }
    }
}
