package dev.slne.surf.core.api.server

import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.server.state.SurfServerState
import java.time.OffsetDateTime
import java.util.UUID
import org.jetbrains.annotations.ApiStatus

/**
 * A backend server ([SurfServer]) or proxy ([SurfProxyServer]) running in the network, as the
 * server registry knew it when it was looked up (`SurfCoreApi.server(name)`, `servers()`, …).
 *
 * **Snapshot and live parts.** The properties ([state], [maxPlayers], …) are a snapshot of the
 * registry entry at the time of the lookup and do not change afterwards; look the server up again
 * for fresh values. The player members ([players], [playerCount], [freeSlots]) are live: they read
 * the network's session map on every call, which is local but walks every online player, so do
 * not call them in a tight loop.
 *
 * **Identity** is the [name]. Compare servers by `name`; two snapshots of the same server taken
 * before and after a state change are not `equal`.
 *
 * Only surf-core creates instances; plugins must not implement this interface (new members may be
 * added in any minor release). The wire format surf-core uses for servers is internal.
 */
@ApiStatus.NonExtendable
public interface CommonSurfServer {
    /** The stable identity of the server: `serverName` in its `config.yml`. */
    public val name: String

    /** The name shown to players; may change between restarts. */
    public val displayName: String

    /** The group (category) of the server, e.g. `lobby`. */
    public val category: String

    /** The id of this server's config; may change when the config file is lost. Use [name] as key. */
    public val uuid: UUID

    /** The lifecycle state when the server was looked up. */
    public val state: SurfServerState

    /** The player limit when the server was looked up. */
    public val maxPlayers: Int

    /** When the server started. */
    public val startedAt: OffsetDateTime

    /**
     * The players online on this server (backend) or connected through it (proxy), live (see the
     * class KDoc for the cost).
     */
    public val players: List<SurfPlayer>

    /** The number of [players], live. */
    public val playerCount: Int get() = players.size

    /** How many more players fit until [maxPlayers] is reached (never negative), live. */
    public val freeSlots: Int get() = (maxPlayers - playerCount).coerceAtLeast(0)

    /**
     * Whether players may be sent here as far as the server itself is concerned: it is
     * [SurfServerState.RUNNING]. Join requirements (whitelist, maintenance, a full server) are
     * checked when a player connects and may still refuse them.
     */
    public val isJoinable: Boolean get() = state == SurfServerState.RUNNING

    /** Whether this server belongs to the group [category]. */
    public fun isIn(category: String): Boolean = this.category == category

    /** Whether this is a proxy. */
    public fun isProxy(): Boolean = this is SurfProxyServer

    /** Whether this is a backend server. */
    public fun isBackend(): Boolean = this is SurfServer

    public companion object {
        @Deprecated("Use SurfCoreApi.commonServer(name)", ReplaceWith("SurfCoreApi.commonServer(name)", "dev.slne.surf.core.api.SurfCoreApi"))
        public operator fun get(name: String): CommonSurfServer? = SurfCoreApi.commonServer(name)

        @Deprecated("Use SurfCoreApi.currentCommonServer()", ReplaceWith("SurfCoreApi.currentCommonServer()", "dev.slne.surf.core.api.SurfCoreApi"))
        public fun current(): CommonSurfServer = SurfCoreApi.currentCommonServer()
    }
}
