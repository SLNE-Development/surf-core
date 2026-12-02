package dev.slne.surf.core.core.common.player.rpc

import dev.slne.surf.api.core.serializer.java.datetime.datetime.offset.SerializableOffsetDateTime
import dev.slne.surf.api.core.serializer.java.uuid.SerializableUUID
import dev.slne.surf.rabbitmq.api.rpc.RpcService
import java.util.*
import kotlinx.serialization.Serializable

/**
 * The stored record of one player (table `surf_players`): every player that ever joined has one.
 */
@Serializable
data class PlayerRecord(
    val uuid: SerializableUUID,
    val name: String?,
    val firstSeen: SerializableOffsetDateTime?,
    val lastSeen: SerializableOffsetDateTime?,
    val latestServer: String?,
    val latestProxy: String?,
)

/**
 * What a player brought along when joining the network, recorded by [PlayerRpcService.recordJoin].
 */
@Serializable
data class PlayerJoin(
    val uuid: SerializableUUID,
    val name: String,
    val ipAddress: String?,
    val textureValue: String?,
    val textureSignature: String?,
    val server: String?,
    val proxy: String?,
)

/** The player registry of the network, owned by the microservice (feature `player`). */
@RpcService
interface PlayerRpcService {
    /** The record of the player identified by [uuid], `null` if they never joined. */
    suspend fun findByUuid(uuid: UUID): PlayerRecord?

    /**
     * The record of the player whose last known name is [name] (ignoring case); if several players
     * used the name, the one seen most recently.
     */
    suspend fun findByName(name: String): PlayerRecord?

    /** The last known name of every player, for name suggestions. */
    suspend fun findKnownNames(): List<String>

    /**
     * Records that [join] happened now: creates the record on the first join, updates name, last
     * seen and server, and adds the name, IP address and skin to the histories when they changed.
     * Returns the updated record.
     */
    suspend fun recordJoin(join: PlayerJoin): PlayerRecord

    /** Records that the player identified by [uuid] left now, last seen on [server] / [proxy]. */
    suspend fun recordLeave(uuid: UUID, server: String?, proxy: String?)
}
