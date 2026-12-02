package dev.slne.surf.core.core.common.server.remote

import dev.slne.surf.redis.request.HandleRedisRequest
import dev.slne.surf.redis.request.RequestContext

object ExecuteCommandRedisListener {
    @HandleRedisRequest
    suspend fun handleExecuteCommandRequest(context: RequestContext<ExecuteCommandServerRequest.Request>) {
        RemoteCommandExecutor.executeCommand(
            context.request.commonSurfServer,
            context.request.command
        )?.let {
            context.respond(
                ExecuteCommandServerRequest.Response(
                    it
                )
            )
        }
    }
}