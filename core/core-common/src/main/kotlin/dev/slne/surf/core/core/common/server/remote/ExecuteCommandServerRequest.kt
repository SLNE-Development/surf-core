package dev.slne.surf.core.core.common.server.remote

import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.core.common.CoreInstance
import dev.slne.surf.redis.request.RedisRequest
import dev.slne.surf.redis.request.RedisResponse
import kotlin.time.Duration.Companion.seconds
import kotlinx.serialization.Serializable

object ExecuteCommandServerRequest {
    @Serializable
    data class Request(
        val commonSurfServer: CommonSurfServer,
        val command: String
    ) : RedisRequest()

    @Serializable
    data class Response(
        val status: Boolean
    ) : RedisResponse()

    suspend fun createRequest(commonSurfServer: CommonSurfServer, command: String) =
        runCatching {
            CoreInstance.redisApi.sendRequest<Response>(
                Request(commonSurfServer, command),
                10.seconds.inWholeMilliseconds
            )
        }.getOrNull() ?: Response(false)
}