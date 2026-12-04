package dev.slne.surf.core.core.client.settings.api

import dev.slne.surf.core.api.settings.setting.SettingKey
import net.kyori.adventure.key.Key
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SettingValueDecodeTest {
    private val api = SurfSettingsApiImpl()
    private val radius = SettingKey.ofInt(Key.key("test", "radius"), defaultValue = 5)

    @Test
    fun `a missing value reads as the key's default`() {
        assertEquals(5, api.decode(radius, null))
    }

    @Test
    fun `a stored value is read with the key`() {
        assertEquals(12, api.decode(radius, "12"))
    }

    @Test
    fun `an unreadable stored value reads as the key's default instead of throwing`() {
        assertEquals(5, api.decode(radius, "true"))
    }
}
