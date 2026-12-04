package dev.slne.surf.core.core.common.transfer

import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.api.server.connection.SurfProxyServerConnectionResult
import dev.slne.surf.core.core.common.CoreInstance
import dev.slne.surf.redis.event.RedisEvent
import dev.slne.surf.redis.request.RedisRequest
import dev.slne.surf.redis.request.RedisResponse
import java.util.*
import kotlin.time.Duration.Companion.seconds
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable
import dev.slne.surf.core.core.common.server.SurfProxyServerData
import dev.slne.surf.core.core.common.server.toData

object SendPlayerToProxyRequest {
    @Serializable
    data class Request(
        val player: SurfPlayer,
        val server: SurfProxyServerData,
        val requestId: @Contextual UUID
    ) : RedisRequest()

    @Serializable
    data object Acknowledged : RedisResponse()

    @Serializable
    data class Response(
        val playerUuid: @Contextual UUID,
        val status: SurfProxyServerConnectionResult
    ) : RedisEvent()

    suspend fun createRequest(player: SurfPlayer, server: SurfProxyServer, requestId: UUID) =
        CoreInstance.redisApi.sendRequest<Acknowledged>(
            Request(player, server.toData(), requestId),
            10.seconds.inWholeMilliseconds
        )
}