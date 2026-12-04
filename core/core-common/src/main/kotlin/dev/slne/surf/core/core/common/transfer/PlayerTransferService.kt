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

    /**
     * How long [send] waits for the proxy's result of a server switch before it answers
     * [SurfServerConnectResult.Status.UNKNOWN_ERROR]. Callers that add their own limit (the queue)
     * must wait at least this long, or they give up on switches that still succeed.
     */
    val SERVER_CONNECT_RESULT_TIMEOUT = 45.seconds

    /**
     * Sends [uuid] to [server] and waits for the outcome.
     *
     * @param quiet the caller tells the player itself why a join gate refused them (the queue);
     *   otherwise the proxy shows the refusal
     */
    suspend fun send(uuid: UUID, server: SurfServer, quiet: Boolean = false): SurfServerConnectResult {
        if (SurfCoreApi.isStandalone) {
            return SurfServerConnectResult(SurfServerConnectResult.Status.NO_PROXY, null)
        }

        val requestId = UUID.randomUUID()
        val awaitingResult = PlayerServerConnectionResultWatcher.watch(requestId)
        try {
            try {
                SendPlayerToServerRequest.createRequest(SurfPlayer(uuid), server, requestId, quiet)
            } catch (_: RequestTimeoutException) {
                return SurfServerConnectResult(SurfServerConnectResult.Status.UNKNOWN_ERROR, null)
            }

            return withTimeoutOrNull(SERVER_CONNECT_RESULT_TIMEOUT) { awaitingResult.await() }
                ?: SurfServerConnectResult(SurfServerConnectResult.Status.UNKNOWN_ERROR, null)
        } finally {
            // Whatever ended the wait (result, timeout, failure, cancellation): nobody waits anymore.
            PlayerServerConnectionResultWatcher.forget(requestId)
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
