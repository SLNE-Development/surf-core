package dev.slne.surf.core.microservice.player.table

import dev.slne.surf.core.microservice.CoreSchemas
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PlayerMigrationsTest {
    private val schema = "\"${CoreSchemas.core}\""

    @Test
    fun `version 1 indexes the histories and the lower-case player name`() {
        val migration = PlayerMigrations.all.single { it.version == 1 }

        assertEquals(CoreSchemas.core, migration.schema)
        assertEquals(
            listOf(
                "CREATE INDEX IF NOT EXISTS surf_player_name_history_player_last_seen_idx " +
                        "ON $schema.\"surf_player_name_history\" (surf_player_uuid, last_seen DESC)",
                "CREATE INDEX IF NOT EXISTS surf_player_ip_address_history_player_last_seen_idx " +
                        "ON $schema.\"surf_player_ip_address_history\" (surf_player_uuid, last_seen DESC)",
                "CREATE INDEX IF NOT EXISTS surf_player_textures_history_player_last_seen_idx " +
                        "ON $schema.\"surf_player_textures_history\" (surf_player_uuid, last_seen DESC)",
                "CREATE INDEX IF NOT EXISTS surf_players_lower_name_last_seen_idx " +
                        "ON $schema.\"surf_players\" (lower(name), last_seen DESC NULLS LAST)",
            ),
            migration.statements
        )
    }

    @Test
    fun `index names fit into a PostgreSQL identifier`() {
        val names = PlayerMigrations.all.flatMap { it.statements }
            .map { it.substringAfter("IF NOT EXISTS ").substringBefore(' ') }

        names.forEach { assertEquals(true, it.length <= 63, "$it is longer than 63 characters") }
    }
}
