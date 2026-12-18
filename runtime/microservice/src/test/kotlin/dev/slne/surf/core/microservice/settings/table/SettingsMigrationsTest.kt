package dev.slne.surf.core.microservice.settings.table

import dev.slne.surf.core.microservice.CoreSchemas
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SettingsMigrationsTest {
    private val schema = "\"${CoreSchemas.settings}\""
    private val settings = "$schema.\"settings_settings\""
    private val entries = "$schema.\"settings_entries\""

    @Test
    fun `version 1 turns a disabled friend highlight into the style NONE`() {
        val migration = SettingsMigrations.all.single { it.version == 1 }

        assertEquals(CoreSchemas.settings, migration.schema)
        assertEquals(
            listOf(
                "INSERT INTO $settings (name, default_value, created_at, updated_at) " +
                        "SELECT 'friend:highlight-style', 'BOLD', now(), now() " +
                        "WHERE NOT EXISTS (SELECT 1 FROM $settings WHERE name = 'friend:highlight-style')",
                "INSERT INTO $entries (setting_name, player_uuid, value, created_at, updated_at) " +
                        "SELECT 'friend:highlight-style', legacy.player_uuid, 'NONE', now(), now() " +
                        "FROM $entries legacy " +
                        "WHERE legacy.setting_name = 'friend:highlight-bold' AND lower(legacy.value) <> 'true' " +
                        "AND NOT EXISTS (SELECT 1 FROM $entries style " +
                        "WHERE style.setting_name = 'friend:highlight-style' AND style.player_uuid = legacy.player_uuid)",
            ),
            migration.statements
        )
    }
}
