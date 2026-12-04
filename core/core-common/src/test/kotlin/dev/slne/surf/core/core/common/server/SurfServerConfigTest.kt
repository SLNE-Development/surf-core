package dev.slne.surf.core.core.common.server

import dev.slne.surf.core.core.common.server.config.SurfServerConfig
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SurfServerConfigTest {
    @Test
    fun `lists the identity fields a restart would change`() {
        val running = SurfServerConfig("lobby01", "Lobby 1", "lobby")
        assertEquals(emptyList<String>(), running.differencesTo(running.copy()))
        assertEquals(
            listOf("serverName", "standalone"),
            running.differencesTo(running.copy(serverName = "lobby02", standalone = true))
        )
    }
}
