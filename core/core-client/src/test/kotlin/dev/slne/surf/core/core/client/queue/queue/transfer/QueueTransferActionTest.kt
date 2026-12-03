package dev.slne.surf.core.core.client.queue.queue.transfer

import dev.slne.surf.core.api.server.connection.SurfServerConnectResult.Status
import dev.slne.surf.core.core.client.queue.platform.TransferKickReason
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class QueueTransferActionTest {

    @ParameterizedTest
    @CsvSource(
        "max-players, SERVER_FULL",
        "restart, SERVER_CLOSED",
        "maintenance, SERVER_CLOSED",
        "whitelist, NOT_ALLOWED",
        "discord-link, NOT_ALLOWED",
        "some-plugin-gate, NOT_ALLOWED",
    )
    fun `a refusing join gate decides what the queue does`(requirement: String, expected: TransferAction) {
        assertEquals(expected, QueueTransfer.actionFor(Status.CONNECTION_CANCELLED, requirement) { TransferKickReason.OTHER })
    }

    @ParameterizedTest
    @CsvSource(
        "SUCCESS, DONE",
        "CONNECTION_CANCELLED, PLUGIN_CANCELLED_TRANSFER",
        "ALREADY_CONNECTED, PLAYER_ALREADY_ON_SERVER",
        "CONNECTION_IN_PROGRESS, PLAYER_ALREADY_CONNECTING",
        "SERVER_NOT_FOUND, SERVER_NOT_FOUND",
        "UNKNOWN_ERROR, ERROR",
        "NO_PROXY, ERROR",
        "SERVER_DISCONNECTED, PLAYER_KICKED_FROM_SERVER",
    )
    fun `statuses without a join gate`(status: Status, expected: TransferAction) {
        assertEquals(expected, QueueTransfer.actionFor(status, null) { TransferKickReason.OTHER })
    }

    @ParameterizedTest
    @CsvSource("FULL_SERVER, SERVER_FULL", "NOT_WHITELISTED, NOT_ALLOWED", "OTHER, PLAYER_KICKED_FROM_SERVER")
    fun `a kick during the connection`(reason: TransferKickReason, expected: TransferAction) {
        assertEquals(expected, QueueTransfer.actionFor(Status.SERVER_DISCONNECTED, null) { reason })
    }
}
