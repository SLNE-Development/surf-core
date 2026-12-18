package dev.slne.surf.core.api.player

import dev.slne.surf.api.core.util.requiredService
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.api.server.connection.SurfConnectResult
import java.time.OffsetDateTime
import java.util.UUID
import net.kyori.adventure.text.Component

private val instance = requiredService<SurfPresenceApi>()

/**
 * The online state of players, by uuid. Prefer [PresenceCapability] on a [SurfPlayer], whose
 * members document each function.
 *
 * The non-suspending members read the network's shared session map on this server (cheap, may lag
 * behind another server by a few milliseconds).
 */
public interface SurfPresenceApi {
    /** See [PresenceCapability.isOnline]. */
    public fun isOnline(uuid: UUID): Boolean

    /** See [PresenceCapability.name]. */
    public fun name(uuid: UUID): String?

    /** The name of the backend server the player is on, `null` while offline or between servers. */
    public fun currentServerName(uuid: UUID): String?

    /** The name of the proxy the player is connected through, `null` while offline or standalone. */
    public fun currentProxyName(uuid: UUID): String?

    /** See [PresenceCapability.currentServer]. */
    public fun currentServer(uuid: UUID): SurfServer? = currentServerName(uuid)?.let(SurfCoreApi::server)

    /** See [PresenceCapability.currentProxy]. */
    public fun currentProxy(uuid: UUID): SurfProxyServer? = currentProxyName(uuid)?.let(SurfCoreApi::proxy)

    /** See [PresenceCapability.connectedSince]. */
    public fun connectedSince(uuid: UUID): OffsetDateTime?

    /** See [PresenceCapability.sendText]. */
    public fun sendText(uuid: UUID, text: Component)

    /** See [PresenceCapability.send]. */
    public suspend fun send(uuid: UUID, server: SurfServer): SurfConnectResult

    /** See [PresenceCapability.send]. */
    public suspend fun send(uuid: UUID, proxy: SurfProxyServer): SurfConnectResult

    /** See [PresenceCapability.sendToCategory]. */
    public suspend fun sendToCategory(uuid: UUID, category: String): SurfConnectResult

    /** See [PresenceCapability.hasPermission]. */
    public suspend fun hasPermission(uuid: UUID, permission: String): Boolean

    /** Teleports the player [uuid] to the player [target] across servers, see [PresenceCapability.teleportTo]. */
    public suspend fun teleport(uuid: UUID, target: UUID): SurfTeleportResult

    public companion object : SurfPresenceApi by instance {
        public val INSTANCE: SurfPresenceApi get() = instance
    }
}
