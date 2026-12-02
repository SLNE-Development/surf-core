package dev.slne.surf.core.core.client.minimap.command

import dev.slne.surf.core.core.client.i18n.TestTranslations
import dev.slne.surf.core.core.client.minimap.config.CompanionSettings
import dev.slne.surf.core.core.client.minimap.config.GlobalSettingsConfig
import dev.slne.surf.core.core.client.minimap.config.MinimapCompanionConfig
import dev.slne.surf.core.core.client.minimap.config.XaeroConfig
import dev.slne.surf.core.core.client.minimap.global.GlobalFeature
import dev.slne.surf.core.core.client.minimap.journeymap.JourneyMapChannels
import dev.slne.surf.core.core.client.minimap.service.FakePlayer
import dev.slne.surf.core.core.client.minimap.world.LevelIds
import dev.slne.surf.core.core.client.minimap.world.WorldInfo
import dev.slne.surf.core.core.client.minimap.xaero.XaeroChannels
import dev.slne.surf.core.core.client.minimap.xaero.XaeroSyncService
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.spongepowered.configurate.BasicConfigurationNode

class MapInfoTest {
    private val settings = CompanionSettings()

    @BeforeEach
    fun loadTranslations() {
        TestTranslations.load()
    }

    @Test
    fun `mods are read from the channels the client registered`() {
        val player = FakePlayer(channels = setOf(XaeroChannels.MINIMAP, XaeroChannels.LIB, JourneyMapChannels.PERMISSIONS))
        val info = MapInfo.of(player, "Keviro", settings)

        assertEquals(
            listOf(
                MapMod.XAERO_MINIMAP to true,
                MapMod.XAERO_WORLD_MAP to false,
                MapMod.XAERO_LIB to true,
                MapMod.JOURNEYMAP to true,
                MapMod.VOXELMAP to false,
            ),
            info.mods,
        )
    }

    @Test
    fun `the level id and world name are the ones the mods get`() {
        val player = FakePlayer()
        val info = MapInfo.of(player, "Keviro", settings)

        val levelId = LevelIds.resolve(player.worldKey, player.worldIdentity, settings.config)
        assertEquals(levelId, info.levelId)
        assertEquals(WorldInfo.name(player.worldKey, levelId), info.worldName)
    }

    @Test
    fun `the level id last sent to xaero is shown once there is one`() {
        val player = FakePlayer()
        assertNull(MapInfo.of(player, "Keviro", settings).lastSentLevelId)

        XaeroSyncService.sync(player, XaeroChannels.ALL, settings.config, settings.xaero)
        assertEquals(XaeroSyncService.lastSentLevelId(player.uuid), MapInfo.of(player, "Keviro", settings).lastSentLevelId)
        XaeroSyncService.forget(player.uuid)
    }

    @Test
    fun `enforced options are counted per mod with the global settings applied`() {
        val settings = CompanionSettings(
            config = MinimapCompanionConfig(
                disableMaps = true,
                globalSettings = GlobalSettingsConfig(caveMode = BasicConfigurationNode.root().raw(false)),
            ),
            xaero = XaeroConfig(minimap = mapOf("display_radar" to BasicConfigurationNode.root().raw(false))),
        )
        val info = MapInfo.of(FakePlayer(), "Keviro", settings)

        assertTrue(info.disableMaps)
        assertEquals(3, info.xaeroOptions)
        assertEquals(1, info.journeyMapOptions)
        assertEquals(1, info.voxelMapOptions)
        assertEquals(mapOf(GlobalFeature.CAVE_MODE to false), info.globalOverrides)
    }

    @Test
    fun `the message names the player, the ids and the mods`() {
        val messages = mutableListOf<Component>()
        val audience = object : Audience {
            override fun sendMessage(message: Component) {
                messages += message
            }
        }
        val player = FakePlayer(channels = setOf(XaeroChannels.MINIMAP))
        val info = MapInfo.of(player, "Keviro", settings, MapTrackerInfo(MapTrackerMode.RELATIONS, xaeroPlayers = 2))

        audience.sendMapInfo(info)
        val text = messages.joinToString("\n") { PlainTextComponentSerializer.plainText().serialize(it) }

        assertTrue("Keviro" in text, text)
        assertTrue("${info.levelId}" in text, text)
        assertTrue(info.worldName in text, text)
        assertTrue("Xaero's Minimap ✔" in text, text)
        assertTrue("JourneyMap ✘" in text, text)
        assertTrue("Karten-Info für Keviro" in text, text)
        assertTrue("disable-maps: aus" in text, text)
        assertTrue("Tracker: Freunde/Clan · 2 Spieler auf Xaeros Karte gesendet" in text, text)
        assertEquals(8, text.lines().size, text)
    }

    @Test
    fun `the message is shown in the language of the receiver`() {
        val info = MapInfo.of(FakePlayer(), "Keviro", settings, MapTrackerInfo(MapTrackerMode.EVERYONE, xaeroPlayers = 1))

        val text = PlainTextComponentSerializer.plainText().serialize(mapInfoMessage(info, "en"))

        assertTrue("Map info for Keviro" in text, text)
        assertTrue("(last sent to Xaero: none yet)" in text, text)
        assertTrue("disable-maps: off" in text, text)
        assertTrue("Tracker: everyone sees everyone · 1 player sent to Xaero's map" in text, text)
    }
}
