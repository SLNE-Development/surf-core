package dev.slne.surf.core.core.client.minimap.config

import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.config.FakeConfigRpc
import dev.slne.surf.core.core.client.minimap.xaero.XaeroServerProfile
import dev.slne.surf.core.core.common.config.ConfigIdentity
import java.nio.file.Path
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
    fun `the files are written from the store and publish their edits on reload`(@TempDir folder: Path) = runBlocking {
        val rpc = FakeConfigRpc()
        // Per-server mod rules, as admins set them while the config was in the store.
        rpc.set("minimap", "global", "xaero.minimap.display_radar", "false", "admin")
        rpc.set("minimap", "server:survival01", "config.disable-maps", "true", "admin")
        rpc.set("minimap", "server:lobby01", "config.tracker.friends", "true", "admin")
        ConfigStore.rpcOverride = rpc
        ConfigStore.start(ConfigIdentity("survival01", "survival"), folder)

        val files = folder.resolve("minimap")
        CompanionConfigs.init(files)

        assertEquals(
            setOf("config.yml", "xaero.yml", "journeymap.yml", "voxelmap.yml"),
            files.toFile().list()!!.toSet()
        )
        assertTrue(CompanionConfigs.current.config.disableMaps)
        assertFalse(CompanionConfigs.current.config.tracker.friends)
        assertEquals(mapOf<String, Any>("display_radar" to false), CompanionConfigs.current.xaeroProfile.minimap.values)

        val changed = mutableListOf<CompanionSettings>()
        CompanionConfigs.onChange { changed += it }

        files.resolve("config.yml").writeText("global-settings:\n  cave-mode: false\n")
        val result = CompanionConfigs.reload()

        assertIs<ReloadResult.Reloaded>(result)
        assertSame(result.settings, CompanionConfigs.current)
        assertSame(result.settings, changed.single())
        assertFalse(result.config.disableMaps)
        assertEquals(mapOf<String, Any>("display_radar" to false, "minimap_cave_mode_allowed" to false), result.profile.minimap.values)
        assertEquals(mapOf("caveMapping" to "NONE"), result.journeyMapProfile.values)

        files.resolve("xaero.yml").writeText("minimap: [broken\n")
        assertIs<ReloadResult.Failed>(CompanionConfigs.reload())
        assertSame(result.settings, CompanionConfigs.current)
        assertEquals(1, changed.size)
    }
}
