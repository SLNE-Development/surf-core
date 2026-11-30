package dev.slne.surf.core.core.client.minimap.command

import dev.slne.surf.api.core.messages.adventure.plain
import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.client.minimap.config.CompanionSettings
import dev.slne.surf.core.core.client.minimap.config.JourneyMapConfig
import dev.slne.surf.core.core.client.minimap.config.MinimapCompanionConfig
import dev.slne.surf.core.core.client.minimap.config.ReloadResult
import dev.slne.surf.core.core.client.minimap.config.VoxelMapConfig
import dev.slne.surf.core.core.client.minimap.config.XaeroConfig
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import dev.slne.surf.core.core.client.i18n.TestTranslations
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class ReloadMessagesTest {

    @BeforeEach
    fun loadTranslations() = TestTranslations.load()

    @Test
    fun `the shared reload message names the feature`() {
        assertTrue(
            CommandMessages.configReloaded("minimap", 6).plain()
                .endsWith("Die Konfiguration von minimap wurde neu geladen (6ms).")
        )
    }

    @Test
    fun `a successful minimap reload uses the shared reload message`() {
        val result = ReloadResult.Reloaded(
            CompanionSettings(MinimapCompanionConfig(), XaeroConfig(), JourneyMapConfig(), VoxelMapConfig()),
            6.milliseconds,
        )

        val first = reloadResultMessages(result).first()

        assertEquals(
            CommandMessages.configReloaded("minimap", result.duration.inWholeMilliseconds).plain(),
            first.plain()
        )
    }

    @Test
    fun `a failed minimap reload uses the shared failure message`() {
        val messages = reloadResultMessages(ReloadResult.Failed("xaero.yml", "kaputt", 3.milliseconds))

        assertEquals(1, messages.size)
        assertTrue(
            messages.single().plain().contains(
                "Die Konfiguration von minimap konnte nicht neu geladen werden. Die bisherige Konfiguration bleibt aktiv."
            )
        )
        assertTrue(messages.single().plain().contains("xaero.yml: kaputt"))
    }
}
