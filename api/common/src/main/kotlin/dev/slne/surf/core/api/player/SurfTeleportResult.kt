package dev.slne.surf.core.api.player

import dev.slne.surf.core.api.server.connection.SurfConnectResult

/** The outcome of [PresenceCapability.teleportTo] / [SurfPresenceApi.teleport]. */
public sealed interface SurfTeleportResult {
    /** Whether the teleport happened or is on its way (see [Requested]). */
    public val isSuccessful: Boolean get() = this is Teleported || this is Requested

    /** Both players were on this server and the player stands at the target now. */
    public data object Teleported : SurfTeleportResult

    /**
     * The teleport was handed to the server both players are on now (the player was moved to the
     * target's server first if needed). That server teleports the player and tells them; the call
     * does not wait for it, so a target who leaves in that moment is not reached.
     */
    public data object Requested : SurfTeleportResult

    /** The player to teleport is not online. */
    public data object PlayerOffline : SurfTeleportResult

    /** The target is not on any backend server (offline or between servers). */
    public data object TargetOffline : SurfTeleportResult

    /** Both players should be on this server, but the target could not be found here. */
    public data object TargetNotHere : SurfTeleportResult

    /** Moving the player to the target's server failed; [result] says why. */
    public data class TransferFailed(val result: SurfConnectResult) : SurfTeleportResult
}
