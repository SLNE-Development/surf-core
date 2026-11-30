package dev.slne.surf.core.core.client.config

import dev.slne.surf.core.core.client.tab.config.TablistConfig
import dev.slne.surf.core.core.common.config.ConfigEntry
import dev.slne.surf.core.core.common.config.ConfigIdentity
import dev.slne.surf.core.core.common.config.rpc.ConfigRpcService
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class ConfigStoreTest {
    @TempDir
    lateinit var folder: Path

    /** In-memory stand-in for the microservice. */
    private class FakeConfigRpc : ConfigRpcService {
        val entries = mutableListOf<ConfigEntry>()

        override suspend fun entriesFor(server: String, category: String) =
            entries.filter { ConfigIdentity(server, category).applies(it.scope) }

        override suspend fun entriesOf(feature: String) = entries.filter { it.feature == feature }

        override suspend fun seedDefaults(feature: String, defaults: Map<String, String>): List<String> {
            val missing = defaults.filterKeys { key -> entries.none { it.feature == feature && it.scope == "global" && it.key == key } }
            missing.forEach { (key, value) -> entries += ConfigEntry(feature, "global", key, value) }
            return missing.keys.toList()
        }

        override suspend fun set(feature: String, scope: String, key: String, value: String, author: String): ConfigEntry {
            entries.removeIf { it.feature == feature && it.scope == scope && it.key == key }
            return ConfigEntry(feature, scope, key, value, 1, author).also { entries += it }
        }

        override suspend fun setAll(feature: String, scope: String, values: Map<String, String>, author: String): Int {
            values.forEach { (key, value) -> set(feature, scope, key, value, author) }
            return values.size
        }

        override suspend fun reset(feature: String, scope: String, key: String, default: String?, author: String): Int {
            val removed = entries.count { it.feature == feature && it.scope == scope && it.key == key }
            entries.removeIf { it.feature == feature && it.scope == scope && it.key == key }
            if (default != null) entries += ConfigEntry(feature, scope, key, default)
            return removed
        }
    }

    @Test
    fun `loads, seeds, migrates, reloads and caches`() = runBlocking {
        val rpc = FakeConfigRpc()
        rpc.entries += ConfigEntry("tab", "global", "footer", "\"network footer\"", 1, "admin")
        ConfigStore.rpcOverride = rpc
        ConfigStore.start(ConfigIdentity("lobby01", "lobby"), folder)
        assertTrue(ConfigStore.online)

        // A legacy file of this server with a custom header: migrated into the global scope
        // because nobody edited the header globally yet.
        val legacy = folder.resolve("tab").also { it.toFile().mkdirs() }.resolve("config.yml")
        legacy.writeText("header: legacy header\n")

        val tab = ConfigStore.register<TablistConfig>("tab", legacyFile = legacy)
        assertEquals("legacy header", tab.value.header)
        assertEquals("network footer", tab.value.footer)
        assertFalse(legacy.exists())
        assertTrue(legacy.resolveSibling("config.yml.migrated").exists())
        assertTrue(rpc.entries.any { it.key == "header" && it.scope == "global" && it.updatedBy == "migration:lobby01" })
        assertTrue(rpc.entries.any { it.key == "unknownPlaceholderRefreshSeconds" || it.key == "unknown-placeholder-refresh-seconds" })

        var changed: TablistConfig? = null
        tab.onChange { changed = it }
        rpc.set("tab", "server:lobby01", "header", "\"server header\"", "admin")
        rpc.set("tab", "server:lobby02", "footer", "\"other server\"", "admin")
        ConfigStore.reloadFeature("tab")
        assertEquals("server header", tab.value.header)
        assertEquals("network footer", tab.value.footer)
        assertEquals("server header", changed?.header)

        val cache = folder.resolve("cache").resolve("config.json")
        assertTrue(cache.readText().contains("server header"))
        assertFalse(cache.readText().contains("other server"))

        val parsed = ConfigCommands.parse("header hello world --server lobby01")
        assertEquals("hello world", parsed.rest.substringAfter(' '))
        assertEquals("server:lobby01", parsed.scope.key)
    }
}
