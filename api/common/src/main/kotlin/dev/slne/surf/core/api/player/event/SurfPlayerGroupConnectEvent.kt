package dev.slne.surf.core.api.player.event

import java.util.*

/**
 * [playerUuid] entered the server group [group]: right after [SurfPlayerGlobalConnectEvent] (the
 * group of the first server) and after a [SurfPlayerServerSwitchEvent] to a server of another group.
 *
 * A group is the `category` of a server (`serverCategory` in its `config.yml`, see
 * `CommonSurfServer.category`). Switching between two servers of the same group fires no group
 * event. See [SurfPlayerPresenceEvent] for threading and ordering.
 *
 * @property serverName the server of [group] the player arrived on
 */
public class SurfPlayerGroupConnectEvent(
    override val playerUuid: UUID,
    override val name: String,
    override val sessionId: UUID,
    public val group: String,
    public val serverName: String,
) : SurfPlayerPresenceEvent()
