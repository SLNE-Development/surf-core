package dev.slne.surf.core.api.server

import dev.slne.surf.api.core.serializer.java.datetime.datetime.offset.SerializableOffsetDateTime
import dev.slne.surf.api.core.serializer.java.ip.inetsocket.SerializableInetSocketAddress
import dev.slne.surf.api.core.serializer.java.uuid.SerializableUUID
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.player.SurfPresenceApi
import dev.slne.surf.core.api.server.state.SurfServerState
import kotlinx.serialization.Serializable

@Serializable
data class SurfProxyServer(
    override val name: String,
    override val displayName: String,
    override val category: String,
    override val uuid: SerializableUUID,
    override val state: SurfServerState,
    override val maxPlayers: Int,
    override val startedAt: SerializableOffsetDateTime,
    val address: SerializableInetSocketAddress
) : CommonSurfServer {
    override fun getPlayers(): List<SurfPlayer> =
        SurfCoreApi.onlinePlayers().filter { SurfPresenceApi.currentProxyName(it.uuid) == name }

    override fun getPlayerCount() =
        SurfCoreApi.onlinePlayers().count { SurfPresenceApi.currentProxyName(it.uuid) == name }

    companion object {
        fun current() = SurfCoreApi.getCurrentProxy()
    }
}
