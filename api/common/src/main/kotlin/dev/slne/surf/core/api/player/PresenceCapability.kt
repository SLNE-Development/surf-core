package dev.slne.surf.core.api.player

import dev.slne.surf.api.core.messages.builder.SurfComponentBuilder
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.api.server.connection.SurfConnectResult
import java.time.OffsetDateTime
import java.util.UUID
import net.kyori.adventure.text.Component

/**
 * Whether and where a player is online in the network right now. See [SurfPresenceApi].
 *
 * The properties are read from the network's shared session map without suspending, so they are
 * cheap but may lag behind a change on another server by a few milliseconds. All of them are
 * `null` (or `false`) while the player is offline.
 */
public interface PresenceCapability {
    public val uuid: UUID

    /** Whether this player is connected to the network. Ignores vanish; see `SurfCoreApi.canSee`. */
    public val isOnline: Boolean get() = SurfPresenceApi.isOnline(uuid)

    /** The name this player is connected with, `null` while offline. For offline players use [HistoryCapability.lastKnownName]. */
    public val name: String? get() = SurfPresenceApi.name(uuid)

    /** The backend server this player is on, `null` while offline or between servers. */
    public val currentServer: SurfServer? get() = SurfPresenceApi.currentServer(uuid)

    /** The proxy this player is connected through, `null` while offline (and on a standalone server). */
    public val currentProxy: SurfProxyServer? get() = SurfPresenceApi.currentProxy(uuid)

    /** When this player connected to the network, `null` while offline. */
    public val connectedSince: OffsetDateTime? get() = SurfPresenceApi.connectedSince(uuid)

    /**
     * Whether this player is on the backend server [server] or connected through the proxy
     * [server] (compared by name).
     */
    public fun isOn(server: CommonSurfServer): Boolean = server.name ==
        if (server.isProxy()) SurfPresenceApi.currentProxyName(uuid) else SurfPresenceApi.currentServerName(uuid)

    /** Whether this player is on a backend server of the group [category]. */
    public fun isInCategory(category: String): Boolean = currentServer?.isIn(category) == true

    /** Sends [text] to this player on whichever server they are on; nothing happens while they are offline. */
    public fun sendText(text: Component): Unit = SurfPresenceApi.sendText(uuid, text)

    /**
     * Moves this player to the backend [server] and waits for the result (up to a few seconds;
     * [SurfConnectResult.Failed] when no answer came).
     */
    public suspend fun send(server: SurfServer): SurfConnectResult = SurfPresenceApi.send(uuid, server)

    /** Transfers this player to the [proxy] and waits for the result. */
    public suspend fun send(proxy: SurfProxyServer): SurfConnectResult = SurfPresenceApi.send(uuid, proxy)

    /**
     * Moves this player to a server of the group [category]: the joinable one with the fewest
     * players that still has a free slot (or the one with the fewest players if all are full, so
     * the join requirements decide). [SurfConnectResult.ServerNotFound] when no server of the group
     * runs; [SurfConnectResult.AlreadyConnected] when the player already is in the group.
     */
    public suspend fun sendToCategory(category: String): SurfConnectResult = SurfPresenceApi.sendToCategory(uuid, category)

    /**
     * Whether this player has [permission] in the network, online or offline: read from
     * LuckPerms (which loads the player if this server has not cached them). For a player on this
     * server, the platform's own permission check is cheaper.
     */
    public suspend fun hasPermission(permission: String): Boolean = SurfPresenceApi.hasPermission(uuid, permission)

    /**
     * Teleports this player to [target], on whichever servers both are: moves this player to the
     * target's server first if needed, then teleports them there. See [SurfTeleportResult].
     */
    public suspend fun teleportTo(target: SurfPlayer): SurfTeleportResult = SurfPresenceApi.teleport(uuid, target.uuid)
}

/** Builds a message with [text] and sends it to this player, see [PresenceCapability.sendText]. */
public inline fun PresenceCapability.sendText(text: SurfComponentBuilder.() -> Unit) {
    sendText(SurfComponentBuilder(text))
}
