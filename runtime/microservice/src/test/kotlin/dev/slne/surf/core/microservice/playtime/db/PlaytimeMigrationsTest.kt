package dev.slne.surf.core.microservice.playtime.db

import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.core.microservice.playtime.db.table.PlaytimePayoutsTable
import dev.slne.surf.core.microservice.playtime.db.table.PlaytimeSessionsTable
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PlaytimeMigrationsTest {
    private val schema = "\"${CoreSchemas.playtime}\""

    @Test
    fun `the payouts table lives in the playtime schema`() {
        assertEquals("${CoreSchemas.playtime}.playtime_payouts", PlaytimePayoutsTable.tableName)
    }

    @Test
    fun `version 1 creates the payouts table with its unique index`() {
        val migration = PlaytimeMigrations.all.single { it.version == 1 }

        assertEquals(CoreSchemas.playtime, migration.schema)
        assertEquals(
            listOf(
                "CREATE TABLE IF NOT EXISTS $schema.\"playtime_payouts\" (" +
                        "id BIGSERIAL PRIMARY KEY, player_uuid uuid NOT NULL, server_name VARCHAR(255) NOT NULL, " +
                        "kind VARCHAR(32) NOT NULL, paid_seconds BIGINT NOT NULL)",
                "CREATE UNIQUE INDEX IF NOT EXISTS playtime_payouts_player_server_kind_idx " +
                        "ON $schema.\"playtime_payouts\" (player_uuid, server_name, kind)",
            ),
            migration.statements
        )
    }

    @Test
    fun `version 2 indexes the sessions by end time`() {
        val migration = PlaytimeMigrations.all.single { it.version == 2 }

        assertEquals(CoreSchemas.playtime, migration.schema)
        assertEquals(
            listOf("CREATE INDEX IF NOT EXISTS playtime_sessions_end_time_idx ON $schema.\"playtime_sessions\" (end_time)"),
            migration.statements
        )
    }

    @Test
    fun `version 3 adds the nullable server_id marker to sessions and payouts`() {
        val migration = PlaytimeMigrations.all.single { it.version == 3 }

        assertEquals(CoreSchemas.playtime, migration.schema)
        assertEquals(
            listOf(
                "ALTER TABLE $schema.\"playtime_sessions\" ADD COLUMN IF NOT EXISTS server_id VARCHAR(255)",
                "ALTER TABLE $schema.\"playtime_payouts\" ADD COLUMN IF NOT EXISTS server_id VARCHAR(255)",
                "CREATE INDEX IF NOT EXISTS playtime_sessions_legacy_server_idx " +
                        "ON $schema.\"playtime_sessions\" (server_name) WHERE server_id IS NULL",
                "CREATE INDEX IF NOT EXISTS playtime_payouts_legacy_server_idx " +
                        "ON $schema.\"playtime_payouts\" (server_name) WHERE server_id IS NULL",
            ),
            migration.statements
        )
        // A fresh database gets the column from the table objects, nullable like here.
        assertTrue(PlaytimeSessionsTable.serverId.columnType.nullable)
        assertTrue(PlaytimePayoutsTable.serverId.columnType.nullable)
    }

    @Test
    fun `index names fit into a PostgreSQL identifier`() {
        PlaytimeMigrations.all.flatMap { it.statements }
            .filter { "INDEX" in it }
            .map { it.substringAfter("IF NOT EXISTS ").substringBefore(' ') }
            .forEach { assertTrue(it.length <= 63, "$it is longer than 63 characters") }
    }
}
