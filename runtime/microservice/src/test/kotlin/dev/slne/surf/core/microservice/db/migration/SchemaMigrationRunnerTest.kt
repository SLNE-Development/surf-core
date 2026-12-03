package dev.slne.surf.core.microservice.db.migration

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SchemaMigrationRunnerTest {
    @Test
    fun `the version table lives in the migrated schema`() {
        val ddl = SchemaMigrationRunner.createVersionTable("surf-core")

        assertEquals(
            """
            CREATE TABLE IF NOT EXISTS "surf-core"."schema_version" (
                version     integer     PRIMARY KEY,
                description text        NOT NULL,
                applied_at  timestamptz NOT NULL DEFAULT now()
            )
            """.trimIndent(),
            ddl
        )
    }

    @Test
    fun `recording a version quotes the description`() {
        val migration = sqlMigration("surf-core", 3, "players' names", "SELECT 1")

        assertEquals(
            "INSERT INTO \"surf-core\".\"schema_version\" (version, description) VALUES (3, 'players'' names')",
            SchemaMigrationRunner.recordVersion("surf-core", migration)
        )
    }
}
