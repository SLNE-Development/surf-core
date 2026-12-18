package dev.slne.surf.core.core.common.server.remote

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.core.common.CoreInstance
import dev.slne.surf.core.core.common.util.runCatchingCancellable
import dev.slne.surf.redis.request.RedisRequest
import dev.slne.surf.redis.request.RedisResponse
import kotlin.time.Duration.Companion.seconds
import kotlinx.serialization.Serializable
import dev.slne.surf.core.core.common.server.ServerData
import dev.slne.surf.core.core.common.server.toData

/** Runs a command as the console of another server or proxy, see [RemoteRequestAuth]. */
object ExecuteCommandServerRequest {
    /** The kind signed by [RemoteRequestAuth]. */
    const val KIND = "execute-command"

    private val log = logger()

    @Serializable
    data class Request(
        val commonSurfServer: ServerData,
        val command: String,
        /** `null` (rejected) when the sender has no secret. */
        val signature: RemoteSignature? = null,
    ) : RedisRequest()

    @Serializable
    data class Response(
        val status: Boolean
    ) : RedisResponse()

    /**
     * Sends [command] to [commonSurfServer]. `Response(false)` when it was not run, no answer came
     * within 10 s, or remote requests are off (no [RemoteRequestAuth.SECRET_ENV] here).
     */
    suspend fun createRequest(commonSurfServer: CommonSurfServer, command: String): Response {
        val signature = RemoteRequestAuth.sign(KIND, RemoteRequestAuth.target(commonSurfServer), command) ?: run {
            log.atWarning().log("Not sending a remote command: %s is not set", RemoteRequestAuth.SECRET_ENV)
            return Response(false)
        }
        return runCatchingCancellable {
            CoreInstance.redisApi.sendRequest<Response>(
                Request(commonSurfServer.toData(), command, signature),
                10.seconds.inWholeMilliseconds
            )
        }.getOrNull() ?: Response(false)
    }
}
