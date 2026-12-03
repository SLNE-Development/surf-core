package dev.slne.surf.core.core.client.queue.queue.transfer

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.api.server.connection.SurfServerConnectResult
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.join.MaxPlayersRequirement
import dev.slne.surf.core.core.client.queue.platform.QueuePlatform
import dev.slne.surf.core.core.client.queue.platform.TransferKickReason
import dev.slne.surf.core.core.client.transfer.TransferMessages
import dev.slne.surf.core.core.common.transfer.PlayerTransferService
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

        /**
         * The queue's own limit for one transfer: longer than [PlayerTransferService]'s wait, so a
         * switch that still succeeds is never counted as a timeout.
         */
        private val CONNECT_TIMEOUT = PlayerTransferService.SERVER_CONNECT_RESULT_TIMEOUT + 5.seconds

        /** Join gates that refuse everyone for a while: the queue waits instead of removing players. */
        private val CLOSING_REQUIREMENTS = setOf(
            "restart", // Paper's restart countdown (RestartRequirement)
            "maintenance", // the proxy's server maintenance (MaintenanceRequirement)
        )

        /**
         * Maps the [status] of a switch to what the queue does with the player. [deniedBy] is the
         * join gate that refused it ([SurfServerConnectResult.deniedBy]); [kickReason] resolves why
         * the server disconnected the player.
         */
        fun actionFor(
            status: SurfServerConnectResult.Status,
            deniedBy: String?,
            kickReason: () -> TransferKickReason,
        ): TransferAction = when (status) {
            SurfServerConnectResult.Status.SERVER_NOT_FOUND -> TransferAction.SERVER_NOT_FOUND
            SurfServerConnectResult.Status.ALREADY_CONNECTED -> TransferAction.PLAYER_ALREADY_ON_SERVER
            SurfServerConnectResult.Status.CONNECTION_CANCELLED -> when {
                deniedBy == null -> TransferAction.PLUGIN_CANCELLED_TRANSFER
                deniedBy == MaxPlayersRequirement.ID -> TransferAction.SERVER_FULL
                deniedBy in CLOSING_REQUIREMENTS -> TransferAction.SERVER_CLOSED
                else -> TransferAction.NOT_ALLOWED
            }

            SurfServerConnectResult.Status.CONNECTION_IN_PROGRESS -> TransferAction.PLAYER_ALREADY_CONNECTING
            SurfServerConnectResult.Status.SERVER_DISCONNECTED -> when (kickReason()) {
                TransferKickReason.FULL_SERVER -> TransferAction.SERVER_FULL
                TransferKickReason.NOT_WHITELISTED -> TransferAction.NOT_ALLOWED
                TransferKickReason.OTHER -> TransferAction.PLAYER_KICKED_FROM_SERVER
            }

            SurfServerConnectResult.Status.SUCCESS -> TransferAction.DONE
            SurfServerConnectResult.Status.UNKNOWN_ERROR -> TransferAction.ERROR
            // A standalone server has no proxy to move the player with.
            SurfServerConnectResult.Status.NO_PROXY -> TransferAction.ERROR
        }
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

            return TransferPreparation.Ready
        } catch (e: Exception) {
            log.atWarning()
                .withCause(e)
                .log("Error while preparing transfer of %s for queue %s", uuid, serverName)
            return TransferPreparation.Rejected(TransferAction.ERROR)
        }
    }

    /**
     * Sends [uuid] to [targetServer] and awaits the outcome for at most [CONNECT_TIMEOUT]. The
     * proxy does not tell the player about a refusing join gate; the queue does (with the returned
     * reason) where it matters.
     */
    suspend fun connect(uuid: UUID, targetServer: SurfServer): Pair<TransferAction, Component?> {
        val start = TimeSource.Monotonic.markNow()
        val result = try {
            withTimeout(CONNECT_TIMEOUT) {
                PlayerTransferService.send(uuid, targetServer, quiet = true)
            }
        } catch (_: TimeoutCancellationException) {
            log.atWarning()
                .log(
                    "Timed out waiting for player %s to connect to server %s after %d ms",
                    uuid,
                    targetServer.name,
                    start.elapsedNow().inWholeMilliseconds
                )
            return TransferAction.TIMEOUT to null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            log.atWarning()
                .withCause(e)
                .log("Error during transfer of %s for queue %s", uuid, serverName)
            return TransferAction.ERROR to null
        }

        log.atInfo()
            .log(
                "Connection of %s to %s finished with %s%s after %d ms",
                uuid,
                targetServer.name,
                result.status,
                result.deniedBy?.let { " (refused by $it)" } ?: "",
                start.elapsedNow().inWholeMilliseconds
            )

        val action = actionFor(result.status, result.deniedBy) { QueuePlatform.consumeKickReason(uuid) }
        val message = if (result.status == SurfServerConnectResult.Status.NO_PROXY) {
            SurfTranslations.translate(uuid, TransferMessages.NO_PROXY_KEY)
        } else {
            result.velocityMessage
        }

        return action to message
    }
}
