package dev.slne.surf.core.api.player.event

import java.util.*

/**
 * [playerUuid] left the network: fired once per network connection that fired a
 * [SurfPlayerGlobalConnectEvent] (same [sessionId]), after its session was removed. Not fired
 * when an outdated connection of a player closes while a newer one is still online (reconnect,
 * double login), and not for logins that never reached a server.
 *
 * Also fired when a node that crashed is detected as dead: the sessions it owned are closed by
 * another node then. See [SurfPlayerPresenceEvent] for threading and ordering.
 *
 * @property proxyName the proxy the player was connected through, `null` on a standalone server
 * @property lastServerName the backend server the player was on last, `null` if none is known
 */
public class SurfPlayerGlobalDisconnectEvent(
    override val playerUuid: UUID,
    override val name: String,
    override val sessionId: UUID,
    public val proxyName: String?,
    public val lastServerName: String?,
) : SurfPlayerPresenceEvent()
