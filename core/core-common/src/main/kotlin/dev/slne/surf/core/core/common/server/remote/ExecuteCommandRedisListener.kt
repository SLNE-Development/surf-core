package dev.slne.surf.core.core.common.server.remote

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.redis.request.HandleRedisRequest
import dev.slne.surf.redis.request.RequestContext

object ExecuteCommandRedisListener {
    private val log = logger()

    @HandleRedisRequest
    suspend fun handleExecuteCommandRequest(context: RequestContext<ExecuteCommandServerRequest.Request>) {
        val request = context.request
        val verdict = RemoteRequestAuth.verify(
            ExecuteCommandServerRequest.KIND, RemoteRequestAuth.target(request.commonSurfServer), request.command, request.signature
        )
        if (verdict != RemoteRequestAuth.Verdict.VALID) {
            log.atWarning().log(
                "Rejected remote command for %s (%s): %s", request.commonSurfServer.name, verdict, request.command
            )
            return
        }

        RemoteCommandExecutor.executeCommand(request.commonSurfServer, request.command)?.let {
            log.atInfo().log("Ran remote command as console: %s", request.command)
            context.respond(ExecuteCommandServerRequest.Response(it))
        }
    }
}
