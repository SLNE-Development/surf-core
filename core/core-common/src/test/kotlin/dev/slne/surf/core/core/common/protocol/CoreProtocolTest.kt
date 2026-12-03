package dev.slne.surf.core.core.common.protocol

import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CoreProtocolTest {
    @Test
    fun `equal versions match`() {
        assertNull(CoreProtocol.mismatch(3, 3))
    }

    @Test
    fun `an older plugin is told to update the plugin`() {
        val problem = CoreProtocol.mismatch(clientVersion = 2, microserviceVersion = 3)!!

        assertTrue("update this server's surf-core plugin" in problem, problem)
    }

    @Test
    fun `a newer plugin is told to update the microservice`() {
        val problem = CoreProtocol.mismatch(clientVersion = 4, microserviceVersion = 3)!!

        assertTrue("update the surf-core microservice" in problem, problem)
    }
}
