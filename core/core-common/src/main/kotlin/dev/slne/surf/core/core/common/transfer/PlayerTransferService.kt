package dev.slne.surf.core.core.common.transfer

import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.api.server.connection.SurfProxyServerConnectionResult
import dev.slne.surf.core.api.server.connection.SurfServerConnectResult
import dev.slne.surf.core.core.common.player.PlayerSessionService
import dev.slne.surf.redis.request.RequestTimeoutException
import java.util.*
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.withTimeoutOrNull

private val SERVER_CONNECT_RESULT_TIMEOUT = 45.seconds
private val PROXY_CONNECT_RESULT_TIMEOUT = 15.seconds

/**
 * Moves players between servers and proxies: asks the proxy the player is connected through and
 * waits for the result. Used by [dev.slne.surf.core.api.player.PresenceCapability.send] and
 * internally by the queue.
 *
 * On a standalone server (no proxy) every transfer answers
 * [SurfServerConnectResult.Status.NO_PROXY] / [SurfProxyServerConnectionResult.Status.NO_PROXY].
 */
object PlayerTransferService {

    suspend fun send(uuid: UUID, server: SurfServer): SurfServerConnectResult {
        if (SurfCoreApi.isStandalone) {
            return SurfServerConnectResult(SurfServerConnectResult.Status.NO_PROXY, null)
        }

        val requestId = UUID.randomUUID()
        val awaitingResult = PlayerServerConnectionResultWatcher.watch(requestId)
        try {
            SendPlayerToServerRequest.createRequest(SurfPlayer(uuid), server, requestId)
        } catch (_: RequestTimeoutException) {
            PlayerServerConnectionResultWatcher.complete(
                requestId,
                SurfServerConnectResult(SurfServerConnectResult.Status.UNKNOWN_ERROR, null)
            )
        }

        return withTimeoutOrNull(SERVER_CONNECT_RESULT_TIMEOUT) { awaitingResult.await() }
            ?: SurfServerConnectResult(SurfServerConnectResult.Status.UNKNOWN_ERROR, null).also {
                PlayerServerConnectionResultWatcher.complete(requestId, it)
            }
    }

    suspend fun send(uuid: UUID, proxy: SurfProxyServer): SurfProxyServerConnectionResult {
        if (SurfCoreApi.isStandalone) {
            return SurfProxyServerConnectionResult(SurfProxyServerConnectionResult.Status.NO_PROXY)
        }

        if (PlayerSessionService.find(uuid)?.currentProxyName == proxy.name) {
            return SurfProxyServerConnectionResult(SurfProxyServerConnectionResult.Status.ALREADY_CONNECTED)
        }

        val awaitingResult = PlayerProxyConnectionResultWatcher.watch(uuid)

        if (!awaitingResult.isCompleted) {
            try {
                SendPlayerToProxyRequest.createRequest(SurfPlayer(uuid), proxy, uuid)
            } catch (_: RequestTimeoutException) {
                PlayerProxyConnectionResultWatcher.complete(
                    uuid,
                    SurfProxyServerConnectionResult(SurfProxyServerConnectionResult.Status.ERR_UNKNOWN)
                )
                PlayerProxyConnectionResultWatcher.cleanUp(uuid)
            }
        }

        return withTimeoutOrNull(PROXY_CONNECT_RESULT_TIMEOUT) {
            awaitingResult.await().also { PlayerProxyConnectionResultWatcher.cleanUp(uuid) }
        } ?: run {
            PlayerProxyConnectionResultWatcher.cleanUp(uuid)
            SurfProxyServerConnectionResult(SurfProxyServerConnectionResult.Status.ERR_UNKNOWN)
        }
    }
}
