package dev.slne.surf.core.api.bitmap.head

import com.sun.net.httpserver.HttpServer
import dev.slne.surf.api.shared.api.util.InternalSurfApi
import dev.slne.surf.core.api.bitmap.head.texture.getTextureStringByUuid
import dev.slne.surf.core.api.bitmap.head.texture.mojangSessionHost
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.*
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

@OptIn(InternalSurfApi::class)
class MojangSessionHostTest {

    @AfterEach
    fun clearProperty() {
        System.clearProperty(PROPERTY)
    }

    @Test
    fun `asks Mojang by default`() {
        assertEquals("https://sessionserver.mojang.com", mojangSessionHost())
    }

    @Test
    fun `asks Mojang if Mojang serves the discovery document`() {
        System.setProperty(PROPERTY, "https://discovery.minecraftservices.com/minecraft/client")

        assertEquals("https://sessionserver.mojang.com", mojangSessionHost())
    }

    @Test
    fun `asks the auth server that serves the discovery document`() {
        val profile = """{"id":"$NOTCH","name":"Notch","properties":[{"name":"textures","value":"skin"}]}"""
        val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.createContext("/session/minecraft/profile/$NOTCH") { exchange ->
            exchange.sendResponseHeaders(200, profile.length.toLong())
            exchange.use { it.responseBody.write(profile.toByteArray()) }
        }
        server.start()

        try {
            System.setProperty(PROPERTY, "http://localhost:${server.address.port}/minecraft/client")

            val textures = getTextureStringByUuid(
                UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5")
            )

            assertEquals("skin", textures)
        } finally {
            server.stop(0)
        }
    }

    private companion object {
        const val PROPERTY = "minecraft.api.discovery.host"
        const val NOTCH = "069a79f444e94726a5befca90e38aaf5"
    }
}
