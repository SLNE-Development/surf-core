package dev.slne.surf.core.api.player.event

import dev.slne.surf.api.core.event.SurfSyncEvent
import dev.slne.surf.core.api.player.SurfPlayer
import java.util.*

/**
 * Base of the network presence events of a player: [SurfPlayerGlobalConnectEvent],
 * [SurfPlayerGlobalDisconnectEvent], [SurfPlayerServerSwitchEvent], [SurfPlayerGroupConnectEvent]
 * and [SurfPlayerGroupDisconnectEvent]. A handler for this type receives all of them.
 *
 * These are ordinary surf-api events (`dev.slne.surf.api.core.event`): register a listener with
 * `SurfEventBus.registerListeners(listener)` and `@SurfEventHandler`, and remove it again with
 * `SurfEventBus.unregisterListeners(listener)` when your plugin disables. They cannot be fired by
 * plugins: surf-core fires them on **every** server and proxy of the network (and on the proxy
 * the player is connected through) after the change was stored, see each event for when exactly.
 *
 * Threading: they are called on a Redis listener thread, never on a server's main/tick thread.
 * Handlers must be quick and must schedule work that touches the platform (worlds, entities, a
 * player object) on the right thread themselves. Events of one player published shortly after one
 * another (a quick reconnect) may be handled in a different order on a remote server; use
 * [sessionId] to tell the connections apart. The session itself is shared through a different
 * Redis channel, so [SurfPlayer.isOnline] may not yet reflect the event while a handler runs.
 *
 * Breaking change in 3.1: replaces `dev.slne.surf.core.api.event.SurfPlayerConnectEvent` and
 * `SurfPlayerDisconnectEvent`, see `docs/api-migration-3.1.md`.
 */
public sealed class SurfPlayerPresenceEvent : SurfSyncEvent() {
    /** The UUID of the player. */
    public abstract val playerUuid: UUID

    /** The name the player is connected with. */
    public abstract val name: String

    /** Identifies the network connection (session) of the player; a reconnect gets a new one. */
    public abstract val sessionId: UUID

    /** The player, online or not. */
    public val player: SurfPlayer get() = SurfPlayer(playerUuid)
}
