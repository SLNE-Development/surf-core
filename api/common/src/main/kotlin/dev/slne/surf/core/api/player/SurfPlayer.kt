package dev.slne.surf.core.api.player

import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.player.serializer.SurfPlayerSerializer
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.api.server.SurfServer
import java.net.InetAddress
import java.time.OffsetDateTime
import java.util.*
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable

@Serializable(with = SurfPlayerSerializer::class)
data class SurfPlayer(
    val uuid: @Contextual UUID,
    var lastKnownName: String?,
    var firstSeen: @Contextual OffsetDateTime?,
    var lastSeen: @Contextual OffsetDateTime?,
    var currentServerName: String? = null,
    var currentProxyName: String? = null,
    var lastKnownIpAddress: @Contextual InetAddress? = null,
    var transferred: Boolean,
    val connectionSessionId: @Contextual UUID? = null,
) {
    val currentServer: SurfServer? get() = currentServerName?.let(SurfCoreApi::getServerByName)
    val currentProxy: SurfProxyServer? get() = currentProxyName?.let(SurfCoreApi::getProxyServerByName)

    val username get() = lastKnownName ?: "#Unbekannt"
    fun isOnline() = SurfCoreApi.getPlayer(uuid) != null
    suspend fun sendAwaiting(server: SurfServer) = SurfCoreApi.sendPlayerAwaiting(this, server)
    suspend fun sendAwaiting(proxy: SurfProxyServer) = SurfCoreApi.sendPlayerAwaiting(this, proxy)

    override fun toString(): String {
        return "SurfPlayer(uuid=$uuid, lastKnownName=$lastKnownName, firstSeen=$firstSeen, lastSeen=$lastSeen, currentServerName=$currentServerName, currentProxyName=$currentProxyName, lastKnownIpAddress=$lastKnownIpAddress)"
    }

}