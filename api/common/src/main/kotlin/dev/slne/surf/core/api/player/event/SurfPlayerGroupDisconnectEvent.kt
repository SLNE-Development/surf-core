package dev.slne.surf.core.api.player.event

import java.util.*

/**
 * [playerUuid] left the server group [group]: before a [SurfPlayerServerSwitchEvent] to a server
 * of another group and before [SurfPlayerGlobalDisconnectEvent]. See [SurfPlayerGroupConnectEvent]
 * for what a group is and [SurfPlayerPresenceEvent] for threading and ordering.
 *
 * @property serverName the server of [group] the player left
 */
public class SurfPlayerGroupDisconnectEvent(
    override val playerUuid: UUID,
    override val name: String,
    override val sessionId: UUID,
    public val group: String,
    public val serverName: String,
) : SurfPlayerPresenceEvent()
