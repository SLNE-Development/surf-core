package dev.slne.surf.core.core.common.server.remote

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.redis.request.HandleRedisRequest
import dev.slne.surf.redis.request.RequestContext

object ShutdownServerRedisListener {
    private val log = logger()

    @HandleRedisRequest
    suspend fun handleShutdownRequest(context: RequestContext<ShutdownServerRequest.Request>) {
        val request = context.request
        val verdict = RemoteRequestAuth.verify(
            ShutdownServerRequest.KIND, RemoteRequestAuth.target(request.commonSurfServer),
            ShutdownServerRequest.payload(request.reason), request.signature
        )
        if (verdict != RemoteRequestAuth.Verdict.VALID) {
            log.atWarning().log("Rejected remote shutdown of %s (%s)", request.commonSurfServer.name, verdict)
            return
        }

        ServerShutdownHandler.shutdown(request.commonSurfServer, request.reason)?.let {
            log.atInfo().log("Shutting down on a remote request")
            context.respond(ShutdownServerRequest.Response(it))
        }
    }
}
