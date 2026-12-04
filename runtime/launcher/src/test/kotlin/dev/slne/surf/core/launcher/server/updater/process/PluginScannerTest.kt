package dev.slne.surf.core.launcher.server.updater.process

import dev.slne.surf.core.launcher.server.updater.TestJars
import java.nio.file.Path
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class PluginScannerTest {
    @TempDir
    lateinit var root: Path

    private val plugins get() = root.resolve("plugins")

    @Test
    fun `ignored and duplicate ids are held back, also when not installed`() = runBlocking {
        TestJars.paper(plugins.resolve("a-1.jar"), "surf-a-paper", "1.0.0")
        TestJars.paper(plugins.resolve("a-2.jar"), "surf-a-paper", "1.0.1")
        TestJars.paper(plugins.resolve("b.jar"), "surf-b-paper", "1.0.0")
        TestJars.paper(plugins.resolve("c.jar"), "surf-c-paper", "1.0.0")

        val scan = PluginScanner(plugins, ignoredPluginIds = setOf("Surf-B-Paper", "surf-missing-paper")).scan()

        assertEquals(listOf("surf-c-paper"), scan.plugins.map { it.name })
        assertEquals(setOf("surf-a-paper", "surf-b-paper", "surf-missing-paper"), scan.heldBack)
    }

    @Test
    fun `without a plugins folder the ignore list is still held back`() = runBlocking {
        val scan = PluginScanner(plugins, ignoredPluginIds = setOf("Surf-X-Paper")).scan()
        assertEquals(emptyList<Any>(), scan.plugins)
        assertEquals(setOf("surf-x-paper"), scan.heldBack)
    }
}
