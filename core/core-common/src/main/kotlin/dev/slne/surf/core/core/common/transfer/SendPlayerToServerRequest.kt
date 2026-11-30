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

object SendPlayerToServerRequest {
    @Serializable
    data class Request(
        val player: SurfPlayer,
        val server: SurfServer,
        val requestId: @Contextual UUID
    ) : RedisRequest()

    @Serializable
    data object Acknowledged : RedisResponse()

    @Serializable
    data class Response(val requestId: @Contextual UUID, val status: SurfServerConnectResult) :
        RedisEvent()

    suspend fun createRequest(player: SurfPlayer, server: SurfServer, requestId: UUID) =
        CoreInstance.redisApi.sendRequest<Acknowledged>(Request(player, server, requestId))
}