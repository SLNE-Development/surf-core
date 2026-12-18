package dev.slne.surf.core.core.common.transfer

import dev.slne.surf.core.api.server.connection.SurfConnectResult
import net.kyori.adventure.text.Component
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ConnectResultsTest {
    private val reason = Component.text("full")

    @Test
    fun `maps every backend connect status`() {
        fun map(status: SurfServerConnectResult.Status, deniedBy: String? = null) =
            SurfServerConnectResult(status, reason, deniedBy).toApi()

        assertEquals(SurfConnectResult.Connected, map(SurfServerConnectResult.Status.SUCCESS))
        assertEquals(SurfConnectResult.AlreadyConnected, map(SurfServerConnectResult.Status.ALREADY_CONNECTED))
        assertEquals(SurfConnectResult.InProgress, map(SurfServerConnectResult.Status.CONNECTION_IN_PROGRESS))
        assertEquals(SurfConnectResult.ServerNotFound, map(SurfServerConnectResult.Status.SERVER_NOT_FOUND))
        assertEquals(SurfConnectResult.NoProxy, map(SurfServerConnectResult.Status.NO_PROXY))
        assertEquals(SurfConnectResult.Kicked(reason), map(SurfServerConnectResult.Status.SERVER_DISCONNECTED))
        assertEquals(SurfConnectResult.Failed(reason), map(SurfServerConnectResult.Status.UNKNOWN_ERROR))

        val denied = map(SurfServerConnectResult.Status.CONNECTION_CANCELLED, "max-players")
        assertEquals(SurfConnectResult.Denied("max-players", reason), denied)
        assertTrue((denied as SurfConnectResult.Denied).isServerFull)
        assertFalse(SurfConnectResult.Denied("whitelist", null).isServerFull)
    }

    @Test
    fun `maps every proxy transfer status`() {
        fun map(status: SurfProxyServerConnectionResult.Status) = SurfProxyServerConnectionResult(status).toApi()

        assertEquals(SurfConnectResult.Connected, map(SurfProxyServerConnectionResult.Status.SUCCESS))
        assertEquals(SurfConnectResult.AlreadyConnected, map(SurfProxyServerConnectionResult.Status.ALREADY_CONNECTED))
        assertEquals(SurfConnectResult.InProgress, map(SurfProxyServerConnectionResult.Status.ALREADY_TRANSFERRING))
        assertEquals(SurfConnectResult.ServerNotFound, map(SurfProxyServerConnectionResult.Status.SERVER_NOT_FOUND))
        assertEquals(SurfConnectResult.NoProxy, map(SurfProxyServerConnectionResult.Status.NO_PROXY))
        assertEquals(SurfConnectResult.Failed(null), map(SurfProxyServerConnectionResult.Status.ERR_UNKNOWN))
    }

    @Test
    fun `only Connected counts as successful`() {
        assertTrue(SurfConnectResult.Connected.isSuccessful)
        assertFalse(SurfConnectResult.AlreadyConnected.isSuccessful)
        assertFalse(SurfConnectResult.Denied(null, null).isSuccessful)
    }
}
