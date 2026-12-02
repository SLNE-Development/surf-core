package dev.slne.surf.core.api.player

import dev.slne.surf.core.api.server.connection.SurfServerConnectResult

/** The outcome of [PresenceCapability.teleportTo] / [SurfPresenceApi.teleport]. */
sealed interface SurfTeleportResult {
    /** Whether the teleport happened or is on its way (see [Requested]). */
    val isSuccessful: Boolean get() = this is Teleported || this is Requested

    /** Both players were on this server and the player stands at the target now. */
    data object Teleported : SurfTeleportResult

    /**
     * The teleport was handed to the server both players are on now (the player was moved to the
     * target's server first if needed). That server teleports the player and tells them; the call
     * does not wait for it, so a target who leaves in that moment is not reached.
     */
    data object Requested : SurfTeleportResult

    /** The player to teleport is not online. */
    data object PlayerOffline : SurfTeleportResult

    /** The target is not on any backend server (offline or between servers). */
    data object TargetOffline : SurfTeleportResult

    /** Both players should be on this server, but the target could not be found here. */
    data object TargetNotHere : SurfTeleportResult

    /** Moving the player to the target's server failed; [result] says why. */
    data class TransferFailed(val result: SurfServerConnectResult) : SurfTeleportResult
}
