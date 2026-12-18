package dev.slne.surf.core.api.player.event

import java.util.*

/**
 * [playerUuid] joined the network: fired once per network connection (session), when the player
 * arrived on their first backend server, not already at login (a login refused or failing before
 * a server is reached fires nothing). See [SurfPlayerPresenceEvent] for threading and ordering.
 *
 * A proxy-to-proxy transfer is a new connection: the player gets a [SurfPlayerGlobalDisconnectEvent]
 * for the old proxy and this event, with [transferred] `true`, for the new one. Ignore events with
 * [transferred] if you only care about players entering the network from outside.
 *
 * @property proxyName the proxy the player is connected through, `null` on a standalone server
 * @property serverName the backend server the player arrived on
 * @property transferred whether the player arrived through a proxy transfer
 */
public class SurfPlayerGlobalConnectEvent(
    override val playerUuid: UUID,
    override val name: String,
    override val sessionId: UUID,
    public val proxyName: String?,
    public val serverName: String,
    public val transferred: Boolean,
) : SurfPlayerPresenceEvent()
