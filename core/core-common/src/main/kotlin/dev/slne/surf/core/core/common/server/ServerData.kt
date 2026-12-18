package dev.slne.surf.core.core.common.server

import dev.slne.surf.api.core.serializer.java.datetime.datetime.offset.SerializableOffsetDateTime
import dev.slne.surf.api.core.serializer.java.ip.inetsocket.SerializableInetSocketAddress
import dev.slne.surf.api.core.serializer.java.uuid.SerializableUUID
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.api.server.state.SurfServerState
import dev.slne.surf.core.core.common.player.PlayerSessionService
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The wire form of a server registry entry (Redis registry, remote requests, transfer requests)
 * and the implementation of the API's [CommonSurfServer]. The API types are interfaces since 3.4;
 * these classes keep the serial names of the older data classes (`dev.slne.surf.core.api.server.*`)
 * only so the JSON discriminator stays stable. 3.4 and older nodes do not interoperate: the registry
 * moved to other Redis keys and wraps each entry, so the whole network updates at once.
 *
 * `equals` compares every field (a state change is a change of the entry); plugins compare by
 * name, see [CommonSurfServer].
 */
@Serializable
sealed interface ServerData : CommonSurfServer {
    /** This entry with [state]. */
    fun withState(state: SurfServerState): ServerData
}

@Serializable
@SerialName("dev.slne.surf.core.api.server.SurfServer")
data class SurfServerData(
    override val name: String,
    override val displayName: String,
    override val category: String,
    override val uuid: SerializableUUID,
    override val state: SurfServerState,
    override val maxPlayers: Int,
    override val startedAt: SerializableOffsetDateTime,
) : ServerData, SurfServer {
    override val players: List<SurfPlayer>
        get() = PlayerSessionService.sessions.filter { it.currentServerName == name }.map { SurfPlayer(it.uuid) }

    override val playerCount: Int
        get() = PlayerSessionService.sessions.count { it.currentServerName == name }

    override fun withState(state: SurfServerState): SurfServerData = copy(state = state)
}

@Serializable
@SerialName("dev.slne.surf.core.api.server.SurfProxyServer")
data class SurfProxyServerData(
    override val name: String,
    override val displayName: String,
    override val category: String,
    override val uuid: SerializableUUID,
    override val state: SurfServerState,
    override val maxPlayers: Int,
    override val startedAt: SerializableOffsetDateTime,
    override val address: SerializableInetSocketAddress,
) : ServerData, SurfProxyServer {
    override val players: List<SurfPlayer>
        get() = PlayerSessionService.sessions.filter { it.currentProxyName == name }.map { SurfPlayer(it.uuid) }

    override val playerCount: Int
        get() = PlayerSessionService.sessions.count { it.currentProxyName == name }

    override fun withState(state: SurfServerState): SurfProxyServerData = copy(state = state)
}

/** This server as its wire form: itself when surf-core created it, a copy of its fields otherwise. */
fun CommonSurfServer.toData(): ServerData = when (this) {
    is ServerData -> this
    is SurfProxyServer -> toData()
    is SurfServer -> toData()
    else -> error("Unknown server type ${this::class.qualifiedName} for $name")
}

/** This backend server as its wire form, see [CommonSurfServer.toData]. */
fun SurfServer.toData(): SurfServerData = this as? SurfServerData
    ?: SurfServerData(name, displayName, category, uuid, state, maxPlayers, startedAt)

/** This proxy as its wire form, see [CommonSurfServer.toData]. */
fun SurfProxyServer.toData(): SurfProxyServerData = this as? SurfProxyServerData
    ?: SurfProxyServerData(name, displayName, category, uuid, state, maxPlayers, startedAt, address)
