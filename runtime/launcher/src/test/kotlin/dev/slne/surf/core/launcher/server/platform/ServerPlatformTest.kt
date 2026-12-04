package dev.slne.surf.core.launcher.server.platform

import java.nio.file.Files
import java.nio.file.Path
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class ServerPlatformTest {
    @TempDir
    lateinit var plugins: Path

    private fun jar(name: String, descriptor: String) {
        JarOutputStream(Files.newOutputStream(plugins.resolve(name))).use { output ->
            output.putNextEntry(JarEntry(descriptor))
            output.write("{}".toByteArray())
            output.closeEntry()
        }
    }

    @Test
    fun `configured platform wins`() {
        Files.createDirectories(plugins.resolve("surf-core-paper"))
        assertEquals(ServerPlatform.MINESTOM, ServerPlatform.detect(plugins, "minestom"))
    }

    @Test
    fun `plugin folders decide, minestom included`() {
        Files.createDirectories(plugins.resolve("surf-redis-minestom"))
        assertEquals(ServerPlatform.MINESTOM, ServerPlatform.detect(plugins, "auto"))
    }

    @Test
    fun `descriptors decide on a fresh server`() {
        jar("a.jar", "velocity-plugin.json")
        jar("b.jar", "velocity-plugin.json")
        jar("c.jar", "plugin.yml")
        assertEquals(ServerPlatform.VELOCITY, ServerPlatform.detect(plugins, ""))
    }

    @Test
    fun `nothing to go by gives null`() {
        assertNull(ServerPlatform.detect(plugins.resolve("missing"), "auto"))
    }

    @Test
    fun `plugin ids map to their platform`() {
        assertEquals(ServerPlatform.PAPER, ServerPlatform.forPluginId("surf-core-paper"))
        assertEquals(ServerPlatform.VELOCITY, ServerPlatform.forPluginId("surf-api-velocity"))
        assertEquals(ServerPlatform.MINESTOM, ServerPlatform.forPluginId("surf-core-minestom"))
        assertEquals(ServerPlatform.PAPER, ServerPlatform.forPluginId("surf-api-paper-server"))
        assertNull(ServerPlatform.forPluginId("LuckPerms"))
    }

    @Test
    fun `done line matches paper and velocity but not chat`() {
        val pattern = checkNotNull(ServerPlatform.PAPER.defaultStartedPattern)
        assertTrue(pattern.containsMatchIn("""[12:00:00 INFO]: Done (12.345s)! For help, type "help""""))
        assertTrue(pattern.containsMatchIn("[12:00:00 INFO]: Done (1,23s)!"))
        assertTrue(!pattern.containsMatchIn("[12:00:00 INFO]: <Steve> Done soon"))
        assertNull(ServerPlatform.MINESTOM.defaultStartedPattern)
    }

    @Test
    fun `server name comes from the surf-core plugin config`() {
        val config = ServerIdentity.configPath(plugins, ServerPlatform.PAPER)
        assertNull(ServerIdentity.readServerName(plugins, ServerPlatform.PAPER))

        Files.createDirectories(config.parent)
        Files.writeString(config, "server-name: unknown\n")
        assertNull(ServerIdentity.readServerName(plugins, ServerPlatform.PAPER))

        Files.writeString(config, "# identity\nserver-name: lobby-1\nserver-display-name: Lobby\n")
        assertEquals("lobby-1", ServerIdentity.readServerName(plugins, ServerPlatform.PAPER))
        assertEquals(
            plugins.resolve("surf-core-velocity").resolve("config.yml"),
            ServerIdentity.configPath(plugins, ServerPlatform.VELOCITY)
        )
    }
}
