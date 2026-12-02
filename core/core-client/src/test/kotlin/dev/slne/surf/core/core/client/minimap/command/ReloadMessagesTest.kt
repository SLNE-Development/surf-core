package dev.slne.surf.core.core.client.minimap.command

import dev.slne.surf.api.core.messages.adventure.plain
import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.client.i18n.TestTranslations
import dev.slne.surf.core.core.client.minimap.config.CompanionSettings
import dev.slne.surf.core.core.client.minimap.config.JourneyMapConfig
import dev.slne.surf.core.core.client.minimap.config.MinimapCompanionConfig
import dev.slne.surf.core.core.client.minimap.config.ReloadResult
import dev.slne.surf.core.core.client.minimap.config.VoxelMapConfig
import dev.slne.surf.core.core.client.minimap.config.XaeroConfig
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.spongepowered.configurate.BasicConfigurationNode

class ReloadMessagesTest {

    @BeforeEach
    fun loadTranslations() = TestTranslations.load()

    @Test
    fun `the shared reload message names the feature`() {
        assertTrue(
            CommandMessages.configReloaded("minimap", 6, "de").plain()
                .endsWith("Die Konfiguration von minimap wurde neu geladen (6ms).")
        )
    }

    @Test
    fun `a successful minimap reload uses the shared reload message`() {
        val result = ReloadResult.Reloaded(
            CompanionSettings(MinimapCompanionConfig(), XaeroConfig(), JourneyMapConfig(), VoxelMapConfig()),
            6.milliseconds,
        )

        val messages = reloadResultMessages(result, "de")

        assertEquals(1, messages.size)
        assertEquals(
            CommandMessages.configReloaded("minimap", result.duration.inWholeMilliseconds, "de").plain(),
            messages.single().plain()
        )
    }

    @Test
    fun `warnings about the options of the map mods are counted`() {
        val xaero = XaeroConfig(minimap = mapOf("minimap_ui_scale" to BasicConfigurationNode.root().raw(99)))
        val result = ReloadResult.Reloaded(
            CompanionSettings(MinimapCompanionConfig(), xaero, JourneyMapConfig(), VoxelMapConfig()),
            6.milliseconds,
        )

        assertTrue(
            reloadResultMessages(result, "de").last().plain()
                .endsWith("1 Warnung(en) zu den Optionen der Karten-Mods, siehe Konsole.")
        )
        assertTrue(
            reloadResultMessages(result, "en").last().plain()
                .endsWith("1 warning about the options of the map mods, see the console.")
        )
    }

    @Test
    fun `a failed minimap reload uses the shared failure message`() {
        val messages = reloadResultMessages(ReloadResult.Failed(3.milliseconds), "de")

        assertEquals(1, messages.size)
        assertTrue(
            messages.single().plain().endsWith(
                "Die Konfiguration von minimap konnte nicht neu geladen werden. Die bisherige Konfiguration bleibt aktiv."
            )
        )
    }
}
