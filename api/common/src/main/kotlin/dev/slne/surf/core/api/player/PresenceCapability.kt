package dev.slne.surf.core.api.player

import dev.slne.surf.api.core.messages.builder.SurfComponentBuilder
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.api.server.connection.SurfProxyServerConnectionResult
import dev.slne.surf.core.api.server.connection.SurfServerConnectResult
import java.time.OffsetDateTime
import java.util.*
import net.kyori.adventure.text.Component

/**
 * Whether and where a player is online in the network right now. See [SurfPresenceApi].
 *
 * The properties are read from the network's shared session map without suspending, so they are
 * cheap but may lag behind a change on another server by a few milliseconds. All of them are
 * `null` (or `false`) while the player is offline.
 */
interface PresenceCapability {
    val uuid: UUID

    /** Whether this player is connected to the network. Ignores vanish; see `SurfCoreApi.canSee`. */
    val isOnline: Boolean get() = SurfPresenceApi.isOnline(uuid)

    /** The name this player is connected with, `null` while offline. For offline players use [HistoryCapability.lastKnownName]. */
    val name: String? get() = SurfPresenceApi.name(uuid)

    /** The backend server this player is on, `null` while offline or between servers. */
    val currentServer: SurfServer? get() = SurfPresenceApi.currentServer(uuid)

    /** The proxy this player is connected through, `null` while offline (and on a standalone server). */
    val currentProxy: SurfProxyServer? get() = SurfPresenceApi.currentProxy(uuid)

    /** When this player connected to the network, `null` while offline. */
    val connectedSince: OffsetDateTime? get() = SurfPresenceApi.connectedSince(uuid)

    /** Sends [text] to this player on whichever server they are on; nothing happens while they are offline. */
    fun sendText(text: Component) = SurfPresenceApi.sendText(uuid, text)

    /** Moves this player to the backend [server] and waits for the result. */
    suspend fun send(server: SurfServer): SurfServerConnectResult = SurfPresenceApi.send(uuid, server)

    /** Transfers this player to the [proxy] and waits for the result. */
    suspend fun send(proxy: SurfProxyServer): SurfProxyServerConnectionResult = SurfPresenceApi.send(uuid, proxy)

    /**
     * Teleports this player to [target], on whichever servers both are: moves this player to the
     * target's server first if needed, then teleports them there. See [SurfTeleportResult].
     */
    suspend fun teleportTo(target: SurfPlayer): SurfTeleportResult = SurfPresenceApi.teleport(uuid, target.uuid)
}

/** Builds a message with [text] and sends it to this player, see [PresenceCapability.sendText]. */
inline fun PresenceCapability.sendText(text: SurfComponentBuilder.() -> Unit) {
    sendText(SurfComponentBuilder(text))
}
