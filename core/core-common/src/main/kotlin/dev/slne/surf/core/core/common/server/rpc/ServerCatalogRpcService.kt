package dev.slne.surf.core.core.common.server.rpc

import dev.slne.surf.api.core.serializer.java.datetime.datetime.offset.SerializableOffsetDateTime
import dev.slne.surf.rabbitmq.api.rpc.RpcService
import kotlinx.serialization.Serializable

/**
 * One server or proxy of the persistent server catalog (API-03): its stable [name] (the identity,
 * `serverName` in its `config.yml`), the last [displayName] and [category] it registered with, and
 * when it was first and last seen running.
 */
@Serializable
data class ServerCatalogEntry(
    val name: String,
    val displayName: String,
    val category: String,
    val proxy: Boolean,
    val firstSeen: SerializableOffsetDateTime,
    val lastSeen: SerializableOffsetDateTime,
)

/** The persistent server catalog, owned by the microservice (feature `server`). */
@RpcService
interface ServerCatalogRpcService {
    /**
     * Records that the server [name] is running now with [displayName] and [category]: creates or
     * updates its entry (last seen now). Also maps playtime rows that still name the server by
     * [displayName] (written before 3.1) to [name]. Returns the entry.
     */
    suspend fun saveServer(name: String, displayName: String, category: String, proxy: Boolean): ServerCatalogEntry

    /** The entry of [name], `null` if no server of that name ever registered. */
    suspend fun findServer(name: String): ServerCatalogEntry?

    /** Every entry, running or not. */
    suspend fun findServers(): List<ServerCatalogEntry>
}
