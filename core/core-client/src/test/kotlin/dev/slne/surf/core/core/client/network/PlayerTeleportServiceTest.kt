package dev.slne.surf.core.core.client.network

import dev.slne.surf.core.api.player.SurfTeleportResult
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.api.server.connection.SurfServerConnectResult
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PlayerTeleportServiceTest {
    private val here = mockk<SurfServer>()
    private val there = mockk<SurfServer>()

    private val sentTo = mutableListOf<SurfServer>()
    private var requests = 0

    private fun teleport(
        playerOnline: Boolean = true,
        playerServer: SurfServer? = here,
        targetServer: SurfServer? = there,
        sendStatus: SurfServerConnectResult.Status = SurfServerConnectResult.Status.SUCCESS,
        teleportLocally: (suspend () -> Boolean)? = null,
    ) = runBlocking {
        PlayerTeleportService.teleport(
            playerOnline = playerOnline,
            playerServer = playerServer,
            targetServer = targetServer,
            send = { server -> sentTo += server; SurfServerConnectResult(sendStatus, null) },
            requestTeleport = { requests++ },
            teleportLocally = teleportLocally,
        )
    }

    @Test
    fun `moves the player to the target's server, then requests the teleport there`() {
        assertEquals(SurfTeleportResult.Requested, teleport())
        assertEquals(listOf(there), sentTo)
        assertEquals(1, requests)
    }

    @Test
    fun `a failed transfer requests nothing`() {
        val result = teleport(sendStatus = SurfServerConnectResult.Status.SERVER_DISCONNECTED)
        assertTrue(result is SurfTeleportResult.TransferFailed)
        assertEquals(SurfServerConnectResult.Status.SERVER_DISCONNECTED,(result as SurfTeleportResult.TransferFailed).result.status)
        assertEquals(0, requests)
    }

    @Test
    fun `an offline target or player is reported without side effects`() {
        assertEquals(SurfTeleportResult.TargetOffline, teleport(targetServer = null))
        assertEquals(SurfTeleportResult.PlayerOffline, teleport(playerOnline = false))
        assertTrue(sentTo.isEmpty())
        assertEquals(0, requests)
    }

    @Test
    fun `on the same server without a local teleporter the teleport is requested`() {
        assertEquals(SurfTeleportResult.Requested, teleport(targetServer = here))
        assertTrue(sentTo.isEmpty())
        assertEquals(1, requests)
    }

    @Test
    fun `on the same server the local teleporter decides`() {
        assertEquals(SurfTeleportResult.Teleported, teleport(targetServer = here, teleportLocally = { true }))
        assertEquals(SurfTeleportResult.TargetNotHere, teleport(targetServer = here, teleportLocally = { false }))
        assertTrue(sentTo.isEmpty())
        assertEquals(0, requests)
    }
}
