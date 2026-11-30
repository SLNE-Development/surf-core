package dev.slne.surf.core.core.client.config

import dev.slne.surf.core.core.client.tab.config.TablistConfig
import dev.slne.surf.core.core.common.config.ConfigTree
import java.nio.file.Path
import kotlinx.serialization.json.JsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir

class ConfigCodecTest {
    @TempDir
    lateinit var folder: Path

    @Test
    fun `defaults come from the data class`() {
        val codec = ConfigCodec(TablistConfig::class.java, folder, "tab")
        val defaults = TablistConfig()
        assertEquals(JsonPrimitive(defaults.header), codec.defaults["header"])
        assertEquals(JsonPrimitive(defaults.footer), codec.defaults["footer"])
        assertEquals(3, codec.defaults.size, codec.defaults.toString())
    }

    @Test
    fun `round trip through json`() {
        val codec = ConfigCodec(TablistConfig::class.java, folder, "tab")
        val changed = ConfigTree.with(codec.defaults, "header", JsonPrimitive("new header"))
        val decoded = codec.decode(changed)
        assertEquals("new header", decoded.header)
        assertEquals(TablistConfig().footer, decoded.footer)
        assertEquals(changed, codec.encode(decoded))
    }

    @Test
    fun `constraint violations are rejected`() {
        val codec = ConfigCodec(TablistConfig::class.java, folder, "tab")
        val key = codec.defaults.keys.single { it != "header" && it != "footer" }
        assertThrows<Exception> { codec.decode(ConfigTree.with(codec.defaults, key, JsonPrimitive(0))) }
    }
}
