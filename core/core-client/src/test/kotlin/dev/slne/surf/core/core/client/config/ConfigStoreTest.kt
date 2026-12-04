package dev.slne.surf.core.core.client.config

import dev.slne.surf.core.core.client.command.CommandOutcome
import dev.slne.surf.core.core.client.tab.config.TablistConfig
import dev.slne.surf.core.core.common.config.ConfigEntry
import dev.slne.surf.core.core.common.config.ConfigIdentity
import dev.slne.surf.core.core.common.config.rpc.ConfigRpcService
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText
import dev.slne.surf.core.core.client.feature.FeatureDescriptor
import dev.slne.surf.core.core.client.feature.FeatureSwitches
import dev.slne.surf.core.core.common.config.FEATURE_SWITCHES
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class ConfigStoreTest {
    @TempDir
    lateinit var folder: Path

    /** In-memory stand-in for the microservice. */
    private class FakeConfigRpc : ConfigRpcService {
        val entries = mutableListOf<ConfigEntry>()

        /** `false`: every call fails, as with a microservice that does not answer. */
        var reachable = true

        private fun checkReachable() = check(reachable) { "microservice not reachable" }

        override suspend fun entriesFor(server: String, category: String): List<ConfigEntry> {
            checkReachable()
            return entries.filter { ConfigIdentity(server, category).applies(it.scope) }
        }

        override suspend fun entriesOf(feature: String): List<ConfigEntry> {
            checkReachable()
            return entries.filter { it.feature == feature }
        }

        override suspend fun seedDefaults(feature: String, defaults: Map<String, String>): List<String> {
            checkReachable()
            val missing = defaults.filterKeys { key -> entries.none { it.feature == feature && it.scope == "global" && it.key == key } }
            missing.forEach { (key, value) -> entries += ConfigEntry(feature, "global", key, value) }
            return missing.keys.toList()
        }

        override suspend fun set(feature: String, scope: String, key: String, value: String, author: String): ConfigEntry {
            checkReachable()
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

    @AfterEach
    fun reset() {
        ConfigStore.resetForTests()
        FeatureSwitches.resetForTests()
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

    @Test
    fun `a start without the microservice uses the cache and only a full load ends the retry`() = runBlocking {
        val rpc = FakeConfigRpc()
        rpc.entries += ConfigEntry("tab", "global", "footer", "\"cached footer\"", 1, "admin")
        ConfigStore.rpcOverride = rpc
        ConfigStore.start(ConfigIdentity("lobby01", "lobby"), folder)
        ConfigStore.register<TablistConfig>("tab")
        val cache = folder.resolve("cache").resolve("config.json")
        val cached = cache.readText()
        ConfigStore.resetForTests()

        // Restart while the microservice does not answer: the cache is used.
        rpc.reachable = false
        ConfigStore.rpcOverride = rpc
        ConfigStore.start(ConfigIdentity("lobby01", "lobby"), folder, timeout = 100.milliseconds)
        assertFalse(ConfigStore.online)
        val tab = ConfigStore.register<TablistConfig>("tab")
        assertEquals("cached footer", tab.value.footer)

        // The microservice is back; a change event reloads one feature before the retry runs.
        rpc.reachable = true
        rpc.set("tab", "global", "footer", "\"new footer\"", "admin")
        rpc.set("chat", "global", "enabled", "false", "admin")
        assertTrue(ConfigStore.reloadFeature("tab"))
        assertEquals("new footer", tab.value.footer)
        // One feature is fresh, the rest is not: the retry must go on and the cache stays.
        assertFalse(ConfigStore.online)
        assertEquals(cached, cache.readText())
        assertTrue(ConfigStore.entries.none { it.feature == "chat" })

        ConfigStore.syncOnce()
        assertTrue(ConfigStore.online)
        assertTrue(ConfigStore.entries.any { it.feature == "chat" })
        assertTrue(cache.readText().contains("new footer"))
    }

    @Test
    fun `a start without microservice and cache uses the defaults and migrates legacy files later`() = runBlocking {
        val rpc = FakeConfigRpc().apply { reachable = false }
        ConfigStore.rpcOverride = rpc
        ConfigStore.start(ConfigIdentity("lobby01", "lobby"), folder, timeout = 100.milliseconds)
        assertFalse(ConfigStore.online)
        assertTrue(ConfigStore.entries.isEmpty())

        val legacy = folder.resolve("tab").also { it.toFile().mkdirs() }.resolve("config.yml")
        legacy.writeText("header: legacy header\n")
        val tab = ConfigStore.register<TablistConfig>("tab", legacyFile = legacy)
        // Used locally, not migrated yet.
        assertEquals("legacy header", tab.value.header)
        assertTrue(legacy.exists())

        rpc.reachable = true
        ConfigStore.syncOnce()
        assertTrue(ConfigStore.online)
        assertFalse(legacy.exists())
        assertTrue(rpc.entries.any { it.feature == "tab" && it.key == "header" && it.updatedBy == "migration:lobby01" })
        assertTrue(rpc.entries.any { it.feature == "tab" && it.updatedBy == ConfigEntry.DEFAULT_AUTHOR })
        assertEquals("legacy header", tab.value.header)
    }

    @Test
    fun `the resync applies a change whose message was missed`() = runBlocking {
        val rpc = FakeConfigRpc()
        ConfigStore.rpcOverride = rpc
        ConfigStore.start(ConfigIdentity("lobby01", "lobby"), folder)
        val tab = ConfigStore.register<TablistConfig>("tab")

        // Written to the store, but this server never got the change message.
        rpc.set("tab", "category:lobby", "header", "\"missed\"", "admin")
        assertTrue(tab.value.header != "missed")

        ConfigStore.syncOnce()
        assertEquals("missed", tab.value.header)
    }

    @Test
    fun `an unreadable cache starts offline with the defaults and the retry loads later`() = runBlocking {
        val cache = folder.resolve("cache").also { it.toFile().mkdirs() }.resolve("config.json")
        cache.writeText("{ not json")
        val rpc = FakeConfigRpc()
        rpc.entries += ConfigEntry("tab", "global", "footer", "\"store footer\"", 1, "admin")
        rpc.reachable = false
        ConfigStore.rpcOverride = rpc
        ConfigStore.start(ConfigIdentity("lobby01", "lobby"), folder, timeout = 100.milliseconds)
        assertFalse(ConfigStore.online)
        val tab = ConfigStore.register<TablistConfig>("tab")
        assertEquals(TablistConfig().footer, tab.value.footer)

        rpc.reachable = true
        ConfigStore.syncOnce()
        assertTrue(ConfigStore.online)
        assertEquals("store footer", tab.value.footer)
    }

    @Test
    fun `config set refuses a feature that neither runs here nor has entries`() = runBlocking {
        val rpc = FakeConfigRpc()
        rpc.entries += ConfigEntry("elsewhere", "global", "header", "\"x\"", 1, "admin")
        ConfigStore.rpcOverride = rpc
        ConfigStore.start(ConfigIdentity("lobby01", "lobby"), folder)

        val typo = ConfigCommands.set("en", "tabb", "header hi", "admin")
        assertTrue(typo is CommandOutcome.Failure)
        assertTrue(rpc.entries.none { it.feature == "tabb" })

        // Runs on another server only: it has entries in the store.
        val elsewhere = ConfigCommands.set("en", "elsewhere", "header hi  there --server lobby02", "admin")
        assertTrue(elsewhere is CommandOutcome.Reply, elsewhere.toString())
        assertEquals("\"hi  there\"", rpc.entries.single { it.scope == "server:lobby02" }.value)

        // The feature switches are always known.
        val switch = ConfigCommands.set("en", FEATURE_SWITCHES, "tab false --server lobby01", "admin")
        assertTrue(switch is CommandOutcome.Reply, switch.toString())
    }

    @Test
    fun `export and import of a feature not registered here keep the seeded defaults`() = runBlocking {
        val rpc = FakeConfigRpc()
        rpc.entries += ConfigEntry("elsewhere", "global", "header", "\"H\"")
        rpc.entries += ConfigEntry("elsewhere", "global", "footer", "\"edited\"", 1, "admin")
        ConfigStore.rpcOverride = rpc
        ConfigStore.start(ConfigIdentity("lobby01", "lobby"), folder)

        val export = ConfigCommands.export("en", "elsewhere", "")
        assertTrue(export is CommandOutcome.Reply, export.toString())
        val file = folder.resolve("config-export").resolve("elsewhere.yml")
        val exported = file.readText()
        assertTrue("header" in exported && "edited" in exported, exported)

        // Re-importing the export changes nothing: the unedited header is not pinned by the admin.
        ConfigCommands.import("en", "elsewhere", "", "admin")
        assertEquals("default", rpc.entries.single { it.key == "header" }.updatedBy)

        // Only a key that really differs is written.
        file.writeText(exported.replace("edited", "new footer"))
        ConfigCommands.import("en", "elsewhere", "", "admin")
        assertEquals("default", rpc.entries.single { it.key == "header" }.updatedBy)
        assertEquals("\"new footer\"", rpc.entries.single { it.key == "footer" }.value)
    }

    @Test
    fun `config command lines keep the value as typed and read the scope flag only at the end`() {
        val spaced = ConfigCommands.parse("header Hallo  Welt --server lobby01")
        assertEquals("Hallo  Welt", spaced.valueAfter("header"))
        assertEquals("server:lobby01", spaced.scope.key)

        // A flag inside the value is part of the value.
        val inside = ConfigCommands.parse("help use --global for everything")
        assertEquals("global", inside.scope.key)
        assertEquals("use --global for everything", inside.valueAfter("help"))

        assertEquals("category:lobby", ConfigCommands.parse("header x --category lobby").scope.key)
        assertEquals("x", ConfigCommands.parse("header x --global").valueAfter("header"))
        assertEquals(listOf("header", "x"), ConfigCommands.parse("header   x").words)
    }

    @Test
    fun `changed features compares per feature and ignores order`() {
        val a = ConfigEntry("tab", "global", "header", "1")
        val b = ConfigEntry("chat", "global", "enabled", "true")
        assertEquals(emptySet<String>(), ConfigStore.changedFeatures(listOf(a, b), listOf(b, a)))
        assertEquals(setOf("tab"), ConfigStore.changedFeatures(listOf(a, b), listOf(a.copy(value = "2"), b)))
        assertEquals(setOf("chat"), ConfigStore.changedFeatures(listOf(a, b), listOf(a)))
    }

    @Test
    fun `switches decided without the store are checked again once it answers`() = runBlocking {
        val rpc = FakeConfigRpc().apply { reachable = false }
        ConfigStore.rpcOverride = rpc
        ConfigStore.start(ConfigIdentity("lobby01", "lobby"), folder, timeout = 100.milliseconds)
        val features = listOf(FeatureDescriptor("core", switchable = false), FeatureDescriptor("tab"))
        val decision = FeatureSwitches.load(features, folder)
        assertEquals(listOf("core", "tab"), decision.enabled)

        rpc.reachable = true
        rpc.set(FEATURE_SWITCHES, "server:lobby01", "tab", "false", "admin")
        // Not loaded yet: nothing to compare with.
        assertNull(FeatureSwitches.recheck())
        ConfigStore.syncOnce()
        assertEquals(listOf("core"), FeatureSwitches.recheck()?.enabled)
    }
}
