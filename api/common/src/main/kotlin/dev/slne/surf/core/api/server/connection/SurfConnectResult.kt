package dev.slne.surf.core.api.server.connection

import net.kyori.adventure.text.Component

/**
 * The outcome of moving a player to a backend server or proxy
 * (`PresenceCapability.send`, `SurfPresenceApi.send`, `sendToCategory`), the same type for both.
 *
 * New variants may be added in a minor release (a new kind of refusal, for example): a `when`
 * over it needs an `else` branch. Use [isSuccessful] when only success matters.
 */
public sealed interface SurfConnectResult {
    /** Whether the player arrived (or is on their way to the proxy, for a transfer). */
    public val isSuccessful: Boolean get() = this === Connected

    /** The player was moved. */
    public data object Connected : SurfConnectResult

    /** The player already is on that server (or connected through that proxy). */
    public data object AlreadyConnected : SurfConnectResult

    /** Another connection or transfer of this player is running. */
    public data object InProgress : SurfConnectResult

    /** No running server or proxy of that name, or no running server in that category. */
    public data object ServerNotFound : SurfConnectResult

    /** The player is not connected to the network. */
    public data object PlayerOffline : SurfConnectResult

    /** This is a standalone server without a proxy, which cannot move players. */
    public data object NoProxy : SurfConnectResult

    /**
     * The connection was refused: by a join requirement (`max-players`, `whitelist`, `restart`,
     * `maintenance`, or one a plugin registered) or by another proxy plugin.
     *
     * @property requirement the id of the join requirement that refused it, `null` when none did
     * @property reason the text the player would have seen, if any
     */
    public data class Denied(val requirement: String?, val reason: Component?) : SurfConnectResult {
        /** Whether the server was full (the `max-players` requirement refused the player). */
        public val isServerFull: Boolean get() = requirement == MAX_PLAYERS_REQUIREMENT
    }

    /**
     * The target server disconnected the player while connecting (it kicked them).
     *
     * @property reason the kick message, if any
     */
    public data class Kicked(val reason: Component?) : SurfConnectResult

    /**
     * Something else went wrong (no answer from the proxy in time, an unknown error).
     *
     * @property reason what the proxy reported, if anything
     */
    public data class Failed(val reason: Component?) : SurfConnectResult

    public companion object {
        /** The id of the join requirement that refuses players when a server is full. */
        public const val MAX_PLAYERS_REQUIREMENT: String = "max-players"
    }
}
