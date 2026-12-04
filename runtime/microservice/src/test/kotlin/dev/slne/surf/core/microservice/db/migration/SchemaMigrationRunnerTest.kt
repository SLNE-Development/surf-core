package dev.slne.surf.core.microservice.db.migration

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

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

    @Test
    fun `a migration and its version row run in one explicit transaction`() = runBlocking {
        val sql = mutableListOf<String>()
        val exec: suspend (String) -> Unit = { sql += it }

        SchemaMigrationRunner.atomically(exec) {
            exec("CREATE INDEX a")
            exec("INSERT version")
        }

        assertEquals(listOf("BEGIN", "CREATE INDEX a", "INSERT version", "COMMIT"), sql)
    }

    @Test
    fun `a failing migration is rolled back and not committed`() {
        val sql = mutableListOf<String>()
        val exec: suspend (String) -> Unit = { statement ->
            if (statement == "BROKEN") throw IllegalStateException("statement failed")
            sql += statement
        }

        val error = assertThrows<IllegalStateException> {
            runBlocking {
                SchemaMigrationRunner.atomically(exec) {
                    exec("CREATE INDEX a")
                    exec("BROKEN")
                    exec("INSERT version")
                }
            }
        }

        assertEquals("statement failed", error.message)
        assertEquals(listOf("BEGIN", "CREATE INDEX a", "ROLLBACK"), sql)
    }

    @Test
    fun `a failing rollback keeps the original failure`() {
        val original = IllegalStateException("statement failed")
        val exec: suspend (String) -> Unit = { statement ->
            if (statement == "ROLLBACK") throw IllegalStateException("connection lost")
        }

        val error = assertThrows<IllegalStateException> {
            runBlocking { SchemaMigrationRunner.atomically(exec) { throw original } }
        }

        assertSame(original, error)
        assertEquals("connection lost", error.suppressed.single().message)
    }
}
