package dev.slne.surf.core.core.client.network

import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.player.SurfTeleportResult
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.api.server.connection.SurfServerConnectResult
import dev.slne.surf.core.core.common.CoreInstance
import dev.slne.surf.core.core.common.transfer.redis.SurfPlayerTeleportRequestRedisEvent

/**
 * Cross-server teleports of one player to another, behind `SurfPlayer.teleportTo` and
 * `/surfcore network teleport`: moves the player to the target's server if needed, then hands the
 * teleport to that server with [SurfPlayerTeleportRequestRedisEvent] (its platform listener
 * teleports and tells the player).
 */
object PlayerTeleportService {

    /**
     * Teleports [player] to [target]. [teleportLocally] is for callers that know both players are
     * on this server (a command run by [player]): it teleports right here and returns whether
     * [target] was found. Without it, the same-server case is handed over like any other.
     */
    suspend fun teleport(
        player: SurfPlayer,
        target: SurfPlayer,
        teleportLocally: (suspend () -> Boolean)? = null,
    ): SurfTeleportResult = teleport(
        playerOnline = player.isOnline,
        playerServer = player.currentServer,
        targetServer = target.currentServer,
        send = player::send,
        requestTeleport = {
            CoreInstance.redisApi.publishEvent(SurfPlayerTeleportRequestRedisEvent(player, target))
        },
        teleportLocally = teleportLocally,
    )

    /** The decision behind [teleport], with every side effect passed in (tested on its own). */
    internal suspend fun teleport(
        playerOnline: Boolean,
        playerServer: SurfServer?,
        targetServer: SurfServer?,
        send: suspend (SurfServer) -> SurfServerConnectResult,
        requestTeleport: () -> Unit,
        teleportLocally: (suspend () -> Boolean)?,
    ): SurfTeleportResult {
        if (!playerOnline) return SurfTeleportResult.PlayerOffline
        if (targetServer == null) return SurfTeleportResult.TargetOffline

        if (playerServer != targetServer) {
            val result = send(targetServer)
            if (!result.isSuccessful()) return SurfTeleportResult.TransferFailed(result)
            requestTeleport()
            return SurfTeleportResult.Requested
        }

        if (teleportLocally != null) {
            return if (teleportLocally()) SurfTeleportResult.Teleported else SurfTeleportResult.TargetNotHere
        }

        requestTeleport()
        return SurfTeleportResult.Requested
    }
}
