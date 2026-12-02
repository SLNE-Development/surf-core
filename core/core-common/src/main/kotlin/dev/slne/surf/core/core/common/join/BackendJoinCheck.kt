package dev.slne.surf.core.core.common.join

import dev.slne.surf.api.core.serializer.adventure.component.SerializableComponent
import dev.slne.surf.api.core.serializer.java.uuid.SerializableStringUUID
import dev.slne.surf.redis.request.RedisRequest
import dev.slne.surf.redis.request.RedisResponse
import kotlinx.serialization.Serializable

/**
 * The proxy asks the backend [Request.server] whether the player may join it, before connecting
 * them there. Only that backend answers: [Response.reason] is `null` when the backend's
 * [dev.slne.surf.core.api.join.JoinRequirements] allow the player, otherwise the reason it refuses,
 * written in [Request.language] (the player's language as the proxy knows it; the backend does not
 * know the player yet).
 */
object BackendJoinCheck {
    @Serializable
    data class Request(
        val uuid: SerializableStringUUID,
        val name: String,
        val server: String,
        val language: String? = null,
    ) : RedisRequest()

    @Serializable
    data class Response(
        val requirementId: String?,
        val reason: SerializableComponent?,
    ) : RedisResponse()
}
