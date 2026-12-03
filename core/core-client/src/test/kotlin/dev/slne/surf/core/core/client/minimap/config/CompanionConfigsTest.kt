package dev.slne.surf.core.core.client.minimap.config

import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.minimap.xaero.XaeroServerProfile
import dev.slne.surf.core.core.common.config.ConfigEntry
import dev.slne.surf.core.core.common.config.ConfigIdentity
import dev.slne.surf.core.core.common.config.rpc.ConfigRpcService
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.writeText
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.spongepowered.configurate.BasicConfigurationNode

class CompanionConfigsTest {
    @AfterEach
    fun reset() {
        ConfigStore.resetForTests()
    }

    @Test
    fun `settings parse the xaero config and report its warnings`() {
        val xaero = XaeroConfig(
            minimap = mapOf(
                "display_radar" to BasicConfigurationNode.root().raw(false),
                "minimap_ui_scale" to BasicConfigurationNode.root().raw(99),
            )
        )
        val main = MinimapCompanionConfig(disableMaps = true)
        val journeyMap = JourneyMapConfig(options = mapOf("caveMapping" to BasicConfigurationNode.root().raw("NONE")))
        val voxelMap = VoxelMapConfig(options = mapOf("cavesAllowed" to BasicConfigurationNode.root().raw(false)))

        val result = ReloadResult.Reloaded(CompanionSettings(main, xaero, journeyMap, voxelMap), kotlin.time.Duration.ZERO)

        assertSame(main, result.config)
        assertSame(xaero, result.xaero)
        assertSame(XaeroServerProfile.of(xaero, result.globalSettings), result.profile)
        assertEquals(mapOf<String, Any>("display_radar" to false), result.profile.minimap.values)
        assertEquals(1, result.profile.warnings.size)
        assertSame(journeyMap, result.journeyMap)
        assertEquals(mapOf("caveMapping" to "NONE"), result.journeyMapProfile.values)
        assertSame(voxelMap, result.voxelMap)
        assertEquals(mapOf<String, Any>("cavesAllowed" to false), result.voxelMapProfile.values)
    }

    @Test
    fun `the global settings of the main config apply to every mod`() {
        val main = MinimapCompanionConfig(globalSettings = GlobalSettingsConfig(caveMode = BasicConfigurationNode.root().raw(false)))

        val settings = CompanionSettings(main)

        assertEquals(mapOf<String, Any>("minimap_cave_mode_allowed" to false), settings.xaeroProfile.minimap.values)
        assertEquals(mapOf<String, Any>("cave_mode_allowed" to false), settings.xaeroProfile.worldMap.values)
        assertEquals(mapOf("caveMapping" to "NONE"), settings.journeyMapProfile.values)
        assertEquals(mapOf<String, Any>("cavesAllowed" to false), settings.voxelMapProfile.values)
    }

    @Test
    fun `unknown global values are reported`() {
        val main = MinimapCompanionConfig(globalSettings = GlobalSettingsConfig(radar = BasicConfigurationNode.root().raw("flase")))

        assertEquals(
            listOf("Unknown value \"flase\" for global-settings.radar, using per-mod"),
            CompanionSettings(main).global.warnings
        )
    }

    @Test
    fun `the store migrates the files, applies per-server rules and publishes them on reload`(@TempDir folder: Path) = runBlocking {
        val rpc = FakeConfigRpc()
        ConfigStore.rpcOverride = rpc
        ConfigStore.start(ConfigIdentity("survival01", "survival"), folder)

        val xaeroFile = folder.resolve("xaero.yml")
        xaeroFile.writeText(
            """
            minimap:
              display_radar: false
            """.trimIndent()
        )

        CompanionConfigs.init(folder)

        assertEquals(mapOf<String, Any>("display_radar" to false), CompanionConfigs.current.xaeroProfile.minimap.values)
        assertFalse(xaeroFile.exists())
        assertTrue(folder.resolve("xaero.yml.migrated").exists())
        // Defaults are seeded per section.
        assertEquals(
            setOf("config", "xaero", "journeymap", "voxelmap"),
            rpc.entries.filter { it.feature == "minimap" && it.scope == "global" }.map { it.key.substringBefore('.') }.toSet()
        )

        var changed: CompanionSettings? = null
        CompanionConfigs.onChange { changed = it }

        // A per-server mod rule, as an admin sets it with /surfcore config set … --server survival01.
        rpc.set("minimap", "server:survival01", "config.global-settings.cave-mode", "false", "admin")
        rpc.set("minimap", "server:survival01", "config.disable-maps", "true", "admin")
        rpc.set("minimap", "server:lobby01", "config.tracker.friends", "true", "admin")

        val result = CompanionConfigs.reload()

        assertIs<ReloadResult.Reloaded>(result)
        assertSame(result.settings, CompanionConfigs.current)
        assertSame(result.settings, changed)
        assertTrue(result.config.disableMaps)
        assertFalse(result.config.tracker.friends)
        assertEquals(mapOf<String, Any>("display_radar" to false, "minimap_cave_mode_allowed" to false), result.profile.minimap.values)
        assertEquals(mapOf("caveMapping" to "NONE"), result.journeyMapProfile.values)
    }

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
}
