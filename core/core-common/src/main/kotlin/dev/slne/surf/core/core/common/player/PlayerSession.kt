package dev.slne.surf.core.core.common.player

import dev.slne.surf.api.core.serializer.java.datetime.datetime.offset.SerializableOffsetDateTime
import dev.slne.surf.api.core.serializer.java.uuid.SerializableUUID
import kotlinx.serialization.Serializable

/**
 * The network-wide state of one online player, kept in the shared Redis map
 * `surf-core:player:players` while they are connected: created by the proxy on login (or by a
 * standalone Paper server on join), updated on server switches and removed on disconnect.
 *
 * Internal to surf-core: the API reads it through [dev.slne.surf.core.api.player.PresenceCapability].
 * Instances are immutable; changes go through compare-and-set in [PlayerSessionService] so a stale
 * writer (e.g. a proxy that lost the player) never overwrites a newer session.
 *
 * @property sessionId identifies one connection; a reconnect gets a new one
 * @property ipAddress the address the player connects from, as text
 * @property transferred whether the player arrived through a proxy transfer
 * @property currentGroup the group (category) of [currentServerName], resolved when the server was
 *   written; kept here so the leave or a switch away from a server that has stopped since (and is no
 *   longer in the live registry) still names its group
 * @property announced whether the player arrived on a server and the network join was announced
 *   (`SurfPlayerGlobalConnectEvent`); only then is the leave announced when the session is removed,
 *   by whichever node removes it
 */
@Serializable
data class PlayerSession(
    val uuid: SerializableUUID,
    val name: String,
    val sessionId: SerializableUUID,
    val connectedSince: SerializableOffsetDateTime,
    val firstSeen: SerializableOffsetDateTime,
    val currentServerName: String? = null,
    val currentProxyName: String? = null,
    val ipAddress: String? = null,
    val transferred: Boolean = false,
    val announced: Boolean = false,
    val currentGroup: String? = null,
)
