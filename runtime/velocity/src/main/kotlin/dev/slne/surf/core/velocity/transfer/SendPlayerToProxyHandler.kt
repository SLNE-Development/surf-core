package dev.slne.surf.core.velocity.transfer

import com.github.shynixn.mccoroutine.velocity.launch
import com.velocitypowered.api.network.ProtocolVersion
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.server.connection.SurfProxyServerConnectionResult
import dev.slne.surf.core.core.common.CoreInstance
import dev.slne.surf.core.core.common.transfer.SendPlayerToProxyRequest
import dev.slne.surf.core.velocity.plugin
import dev.slne.surf.redis.request.HandleRedisRequest
import dev.slne.surf.redis.request.RequestContext
import kotlin.coroutines.cancellation.CancellationException
import kotlin.jvm.optionals.getOrNull
import kotlinx.coroutines.future.await

object SendPlayerToProxyHandler {
    private val log = logger()

    @HandleRedisRequest
    fun handlePlayerSendRequest(context: RequestContext<SendPlayerToProxyRequest.Request>) {
        val request = context.request
        val player = plugin.proxy.getPlayer(request.player.uuid).getOrNull() ?: return
        val proxy = request.server

        plugin.container.launch {
            context.respond(SendPlayerToProxyRequest.Acknowledged).await()

            // Transfers exist since 1.20.5; older clients would make Velocity throw.
            if (player.protocolVersion.lessThan(ProtocolVersion.MINECRAFT_1_20_5)) {
                fail(player.uniqueId, "client ${player.protocolVersion} cannot be transferred")
                return@launch
            }

            try {
                player.transferToHost(proxy.address)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.atWarning().withCause(e).log("Failed to transfer %s to proxy %s", player.username, proxy.name)
                fail(player.uniqueId, e.message ?: e.javaClass.simpleName)
            }
        }
    }

    /** Answers the waiting caller right away instead of letting it run into its timeout. */
    private suspend fun fail(uuid: java.util.UUID, reason: String) {
        log.atInfo().log("Transfer of %s to another proxy failed: %s", uuid, reason)
        CoreInstance.redisApi.publishEvent(
            SendPlayerToProxyRequest.Response(
                uuid,
                SurfProxyServerConnectionResult(SurfProxyServerConnectionResult.Status.ERR_UNKNOWN),
            )
        ).await()
    }
}
