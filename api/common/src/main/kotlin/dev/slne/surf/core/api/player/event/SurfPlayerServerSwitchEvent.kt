package dev.slne.surf.core.api.player.event

import java.util.*

/**
 * [playerUuid] moved from the backend server [fromServerName] to [toServerName] within the same
 * network connection ([sessionId]), after the session was updated. The first server of a
 * connection is announced by [SurfPlayerGlobalConnectEvent] instead.
 *
 * If the two servers belong to different groups, a [SurfPlayerGroupDisconnectEvent] for the old
 * group is fired before and a [SurfPlayerGroupConnectEvent] for the new group after this event.
 * See [SurfPlayerPresenceEvent] for threading and ordering.
 */
public class SurfPlayerServerSwitchEvent(
    override val playerUuid: UUID,
    override val name: String,
    override val sessionId: UUID,
    public val fromServerName: String,
    public val toServerName: String,
) : SurfPlayerPresenceEvent()
