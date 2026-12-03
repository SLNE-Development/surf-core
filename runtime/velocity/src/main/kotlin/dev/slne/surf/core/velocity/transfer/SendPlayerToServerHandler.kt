package dev.slne.surf.core.velocity.transfer

import com.github.shynixn.mccoroutine.velocity.launch
import com.velocitypowered.api.proxy.ConnectionRequestBuilder
import com.velocitypowered.api.proxy.Player
import com.velocitypowered.api.proxy.server.RegisteredServer
import dev.slne.surf.core.api.server.connection.SurfServerConnectResult
import dev.slne.surf.core.core.common.CoreInstance
import dev.slne.surf.core.core.common.transfer.SendPlayerToServerRequest
import dev.slne.surf.core.velocity.plugin
import dev.slne.surf.redis.request.HandleRedisRequest
import dev.slne.surf.redis.request.RequestContext
import kotlin.coroutines.cancellation.CancellationException
import kotlin.jvm.optionals.getOrNull
import kotlinx.coroutines.future.await

object SendPlayerToServerHandler {
    @HandleRedisRequest
    fun handlePlayerSendRequest(context: RequestContext<SendPlayerToServerRequest.Request>) {
        val request = context.request
        val player = plugin.proxy.getPlayer(request.player.uuid).getOrNull() ?: return

        plugin.container.launch {
            context.respond(SendPlayerToServerRequest.Acknowledged).await()

            val server = plugin.proxy.getServer(request.server.name).getOrNull()
            if (server == null) {
                CoreInstance.redisApi.publishEvent(
                    SendPlayerToServerRequest.Response(
                        request.requestId,
                        SurfServerConnectResult(
                            SurfServerConnectResult.Status.SERVER_NOT_FOUND,
                            null
                        )
                    )
                ).await()
            } else {
                CoreInstance.redisApi.publishEvent(
                    SendPlayerToServerRequest.Response(
                        request.requestId,
                        player.connectAwaiting(server, quiet = request.quiet)
                    )
                ).await()
            }
        }
    }

}

/**
 * Connects this player to [server] and awaits the outcome. A connection refused by a join gate
 * answers [SurfServerConnectResult.Status.CONNECTION_CANCELLED] with the gate's id
 * ([SurfServerConnectResult.deniedBy]) and its reason, see [ServerConnectDenials].
 *
 * @param quiet the requester tells the player about a refusal itself
 */
suspend fun Player.connectAwaiting(server: RegisteredServer, quiet: Boolean = false): SurfServerConnectResult = try {
    val (result, denial) = ServerConnectDenials.track(uniqueId, server.serverInfo.name, quiet) {
        createConnectionRequest(server)
            .connect()
            .await()
            .convertResult()
    }

    if (denial != null && result.status == SurfServerConnectResult.Status.CONNECTION_CANCELLED) {
        SurfServerConnectResult(result.status, denial.reason, denial.requirementId)
    } else {
        result
    }
} catch (e: Exception) {
    if (e is CancellationException) throw e
    plugin.logger.warn("Failed to connect player $username to server ${server.serverInfo.name}", e)
    SurfServerConnectResult(SurfServerConnectResult.Status.UNKNOWN_ERROR, null)
}

fun ConnectionRequestBuilder.Result.convertResult(): SurfServerConnectResult {
    val resultStatus = when (this.status) {
        ConnectionRequestBuilder.Status.ALREADY_CONNECTED -> SurfServerConnectResult.Status.ALREADY_CONNECTED
        ConnectionRequestBuilder.Status.CONNECTION_IN_PROGRESS -> SurfServerConnectResult.Status.CONNECTION_IN_PROGRESS
        ConnectionRequestBuilder.Status.CONNECTION_CANCELLED -> SurfServerConnectResult.Status.CONNECTION_CANCELLED
        ConnectionRequestBuilder.Status.SERVER_DISCONNECTED -> SurfServerConnectResult.Status.SERVER_DISCONNECTED
        ConnectionRequestBuilder.Status.SUCCESS -> SurfServerConnectResult.Status.SUCCESS
    }

    return SurfServerConnectResult(resultStatus, this.reasonComponent.getOrNull())
}
