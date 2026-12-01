package dev.slne.surf.core.api.player

import dev.slne.surf.api.core.util.requiredService
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.api.server.connection.SurfProxyServerConnectionResult
import dev.slne.surf.core.api.server.connection.SurfServerConnectResult
import java.time.OffsetDateTime
import java.util.*
import net.kyori.adventure.text.Component

private val instance = requiredService<SurfPresenceApi>()

/**
 * The online state of players, by uuid. Prefer [PresenceCapability] on a [SurfPlayer].
 */
interface SurfPresenceApi {
    fun isOnline(uuid: UUID): Boolean
    fun name(uuid: UUID): String?
    fun currentServerName(uuid: UUID): String?
    fun currentProxyName(uuid: UUID): String?
    fun currentServer(uuid: UUID): SurfServer? = currentServerName(uuid)?.let(SurfCoreApi::getServerByName)
    fun currentProxy(uuid: UUID): SurfProxyServer? = currentProxyName(uuid)?.let(SurfCoreApi::getProxyServerByName)
    fun connectedSince(uuid: UUID): OffsetDateTime?

    fun sendText(uuid: UUID, text: Component)
    suspend fun send(uuid: UUID, server: SurfServer): SurfServerConnectResult
    suspend fun send(uuid: UUID, proxy: SurfProxyServer): SurfProxyServerConnectionResult

    /** Teleports the player [uuid] to the player [target] across servers, see [PresenceCapability.teleportTo]. */
    suspend fun teleport(uuid: UUID, target: UUID): SurfTeleportResult

    companion object : SurfPresenceApi by instance {
        val INSTANCE: SurfPresenceApi get() = instance
    }
}
