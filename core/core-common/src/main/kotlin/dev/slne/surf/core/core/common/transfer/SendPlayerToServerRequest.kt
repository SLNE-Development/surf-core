package dev.slne.surf.core.core.common.transfer

import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.api.server.connection.SurfServerConnectResult
import dev.slne.surf.core.core.common.CoreInstance
import dev.slne.surf.redis.event.RedisEvent
import dev.slne.surf.redis.request.RedisRequest
import dev.slne.surf.redis.request.RedisResponse
import java.util.*
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable
import dev.slne.surf.core.core.common.server.SurfServerData
import dev.slne.surf.core.core.common.server.toData

/**
 * Asks the proxy that holds a player to connect them to a server, in two steps:
 *
 * 1. [Request] goes to every proxy; only the one the player is on answers with [Acknowledged]
 *    (the others ignore it). Without an acknowledgement within surf-redis' request timeout,
 *    [PlayerTransferService] reports `UNKNOWN_ERROR`.
 * 2. The connect result follows as the event [Response], correlated by [Request.requestId], once
 *    Velocity's connect completes. That waits for the backend login and can outlast the request
 *    timeout, which is why it is not the response of the request itself
 *    ([PlayerServerConnectionResultWatcher] waits for it).
 *
 * Folding both into one `sendRequest(…, timeoutMs)` with a timeout above the longest connect
 * would remove the watcher; it changes the wire protocol (docs/protocol.md) and needs every
 * proxy and server on the same release.
 */
object SendPlayerToServerRequest {
    /**
     * @property quiet the caller reports a refusal itself (the queue), so the proxy does not tell
     *   the player why a join gate refused the connection
     */
    @Serializable
    data class Request(
        val player: SurfPlayer,
        val server: SurfServerData,
        val requestId: @Contextual UUID,
        val quiet: Boolean = false,
    ) : RedisRequest()

    @Serializable
    data object Acknowledged : RedisResponse()

    @Serializable
    data class Response(val requestId: @Contextual UUID, val status: SurfServerConnectResult) :
        RedisEvent()

    suspend fun createRequest(player: SurfPlayer, server: SurfServer, requestId: UUID, quiet: Boolean = false) =
        CoreInstance.redisApi.sendRequest<Acknowledged>(Request(player, server.toData(), requestId, quiet))
}