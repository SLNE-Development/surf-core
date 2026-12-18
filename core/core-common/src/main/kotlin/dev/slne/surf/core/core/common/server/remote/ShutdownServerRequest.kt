package dev.slne.surf.core.core.common.server.remote

import dev.slne.surf.api.core.serializer.adventure.component.SerializableComponent
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.core.common.CoreInstance
import dev.slne.surf.core.core.common.util.runCatchingCancellable
import dev.slne.surf.redis.request.RedisRequest
import dev.slne.surf.redis.request.RedisResponse
import kotlin.time.Duration.Companion.seconds
import kotlinx.serialization.Serializable
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import dev.slne.surf.core.core.common.server.ServerData
import dev.slne.surf.core.core.common.server.toData

/** Shuts another server or proxy down, see [RemoteRequestAuth]. */
object ShutdownServerRequest {
    /** The kind signed by [RemoteRequestAuth]. */
    const val KIND = "shutdown"

    private val log = logger()

    @Serializable
    data class Request(
        val commonSurfServer: ServerData,
        val reason: SerializableComponent?,
        /** `null` (rejected) when the sender has no secret. */
        val signature: RemoteSignature? = null,
    ) : RedisRequest()

    @Serializable
    data class Response(
        val status: Boolean
    ) : RedisResponse()

    /** The signed payload of a shutdown: the plain text of [reason] (styling is not signed). */
    fun payload(reason: Component?): String =
        reason?.let { PlainTextComponentSerializer.plainText().serialize(it) }.orEmpty()

    /**
     * Asks [commonSurfServer] to shut down. `Response(false)` when it refused, no answer came
     * within 10 s, or remote requests are off (no [RemoteRequestAuth.SECRET_ENV] here).
     */
    suspend fun createRequest(commonSurfServer: CommonSurfServer, reason: Component?): Response {
        val signature = RemoteRequestAuth.sign(KIND, RemoteRequestAuth.target(commonSurfServer), payload(reason)) ?: run {
            log.atWarning().log("Not sending a remote shutdown: %s is not set", RemoteRequestAuth.SECRET_ENV)
            return Response(false)
        }
        return runCatchingCancellable {
            CoreInstance.redisApi.sendRequest<Response>(
                Request(commonSurfServer.toData(), reason, signature),
                10.seconds.inWholeMilliseconds
            )
        }.getOrNull() ?: Response(false)
    }
}
