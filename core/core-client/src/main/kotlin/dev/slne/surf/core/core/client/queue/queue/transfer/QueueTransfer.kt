package dev.slne.surf.core.core.client.queue.queue.transfer

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.api.server.connection.SurfServerConnectResult
import dev.slne.surf.core.core.client.queue.platform.QueuePlatform
import dev.slne.surf.core.core.client.queue.platform.TransferKickReason
import dev.slne.surf.core.core.common.transfer.PlayerTransferService
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.transfer.TransferMessages
import java.util.*
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import net.kyori.adventure.text.Component

class QueueTransfer(private val serverName: String) {

    companion object {
        private val log = logger()
        private val CONNECT_TIMEOUT = 30.seconds
    }

    fun prepare(uuid: UUID): TransferPreparation {
        try {
            val corePlayer = SurfPlayer(uuid).takeIf { it.isOnline }
                ?: return TransferPreparation.Rejected(TransferAction.PLAYER_NOT_FOUND)
            val currentPlayerServerName = corePlayer.currentServer?.name
                ?: return TransferPreparation.Rejected(TransferAction.PLAYER_NOT_CONNECTED_TO_A_SERVER) // Probably transferring to another proxy

            if (currentPlayerServerName == serverName) {
                return TransferPreparation.Rejected(TransferAction.PLAYER_ALREADY_ON_SERVER)
            }

            return TransferPreparation.Ready(corePlayer)
        } catch (e: Exception) {
            log.atWarning()
                .withCause(e)
                .log("Error while preparing transfer of %s for queue %s", uuid, serverName)
            return TransferPreparation.Rejected(TransferAction.ERROR)
        }
    }

    /**
     * Sends [player] to [targetServer] and awaits the outcome for at most [CONNECT_TIMEOUT].
     */
    suspend fun connect(player: SurfPlayer, targetServer: SurfServer): Pair<TransferAction, Component?> {
        val start = TimeSource.Monotonic.markNow()
        val (status, message) = try {
            withTimeout(CONNECT_TIMEOUT) {
                PlayerTransferService.send(player.uuid, targetServer)
            }
        } catch (_: TimeoutCancellationException) {
            log.atWarning()
                .log(
                    "Timed out waiting for player %s to connect to server %s after %d ms",
                    player.uuid,
                    targetServer.name,
                    start.elapsedNow().inWholeMilliseconds
                )
            return TransferAction.TIMEOUT to null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            log.atWarning()
                .withCause(e)
                .log("Error during transfer of %s for queue %s", player.uuid, serverName)
            return TransferAction.ERROR to null
        }

        log.atInfo()
            .log(
                "Connection of %s to %s finished with %s after %d ms",
                player.uuid,
                targetServer.name,
                status,
                start.elapsedNow().inWholeMilliseconds
            )

        return when (status) {
            SurfServerConnectResult.Status.SERVER_NOT_FOUND -> TransferAction.SERVER_NOT_FOUND
            SurfServerConnectResult.Status.ALREADY_CONNECTED -> TransferAction.PLAYER_ALREADY_ON_SERVER
            SurfServerConnectResult.Status.CONNECTION_CANCELLED -> TransferAction.PLUGIN_CANCELLED_TRANSFER
            SurfServerConnectResult.Status.CONNECTION_IN_PROGRESS -> TransferAction.PLAYER_ALREADY_CONNECTING
            SurfServerConnectResult.Status.SERVER_DISCONNECTED -> {
                when (QueuePlatform.consumeKickReason(player.uuid)) {
                    TransferKickReason.FULL_SERVER -> TransferAction.SERVER_FULL
                    TransferKickReason.NOT_WHITELISTED -> TransferAction.NOT_WHITELISTED
                    TransferKickReason.OTHER -> TransferAction.PLAYER_KICKED_FROM_SERVER
                }
            }

            SurfServerConnectResult.Status.SUCCESS -> TransferAction.DONE
            SurfServerConnectResult.Status.UNKNOWN_ERROR -> TransferAction.ERROR
            // A standalone server has no proxy to move the player with.
            SurfServerConnectResult.Status.NO_PROXY ->
                return TransferAction.ERROR to SurfTranslations.translate(player.uuid, TransferMessages.NO_PROXY_KEY)
        } to message
    }
}
