package dev.slne.surf.core.microservice.db.migration

import dev.slne.surf.core.microservice.CoreSchemas
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Guards the registered migrations, so a numbering clash between two merged branches fails the
 * build instead of a production start.
 */
class CoreMigrationsTest {
    private val schemas = with(CoreSchemas) {
        setOf(core, chat, clan, friends, shrieker, settings, playtime, deathMessages, transaction)
    }

    @Test
    fun `versions are unique per schema`() {
        MigrationPlan.validate(CoreMigrations.all)
    }

    @Test
    fun `every migration targets a CoreSchemas schema`() {
        for (migration in CoreMigrations.all) {
            assertTrue(migration.schema in schemas, "$migration targets an unknown schema")
        }
    }

    @Test
    fun `versions of each schema are contiguous from 1`() {
        for ((schema, migrations) in CoreMigrations.all.groupBy(SchemaMigration::schema)) {
            val versions = migrations.map(SchemaMigration::version).sorted()
            assertTrue(versions == (1..versions.size).toList(), "$schema has gaps: $versions")
        }
    }

    @Test
    fun `sql migrations only use idempotent DDL`() {
        val idempotent = listOf("IF NOT EXISTS", "IF EXISTS")
        for (migration in CoreMigrations.all.filterIsInstance<SqlSchemaMigration>()) {
            for (statement in migration.statements) {
                val ddl = statement.trimStart().uppercase()
                if (ddl.startsWith("CREATE") || ddl.startsWith("DROP") || " ADD " in ddl) {
                    assertTrue(idempotent.any { it in ddl }, "$migration is not idempotent: $statement")
                }
            }
        }
    }
}
