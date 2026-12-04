package dev.slne.surf.core.microservice.db.migration

import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.Table
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.R2dbcTransaction

/**
 * One versioned change to an existing PostgreSQL schema, applied once by [SchemaMigrationRunner]
 * and recorded in that schema's `schema_version` table.
 *
 * See `docs/schema-migrations.md` for how to add one. In short:
 * - [version] is unique and increasing **per schema** ([schema]), starting at 1. Version 0 is the
 *   implicit baseline: the tables as `SchemaUtils.create` makes them plus the legacy repairs that
 *   run in the modules' `createTables`.
 * - [body] runs on the bootstrap connection inside its own explicit `BEGIN` ... `COMMIT`
 *   ([SchemaMigrationRunner.atomically]) and is committed together with its `schema_version` row.
 *   It must use raw SQL only (`exec`), never `SchemaUtils` and no transaction-control statements
 *   (`BEGIN`/`COMMIT`/`ROLLBACK`; a `DO $$ BEGIN ... END $$` block is fine), because those commit
 *   on their own and would split the migration from its version row. Do not catch statement
 *   failures inside [body]: the aborted transaction would be rolled back silently by the `COMMIT`.
 * - [body] must be idempotent (`IF NOT EXISTS`, `IF EXISTS`, ...): the table objects describe the
 *   latest state, so on a fresh database `SchemaUtils.create` may already have done the change.
 *
 * @property schema the schema the migration belongs to, one of [dev.slne.surf.core.microservice.CoreSchemas]
 * @property version position of the migration within [schema], `>= 1`
 * @property description short human-readable summary, stored in `schema_version` and logged
 */
open class SchemaMigration(
    val schema: String,
    val version: Int,
    val description: String,
    val body: suspend R2dbcTransaction.() -> Unit,
) {
    init {
        require(version >= 1) { "Migration versions start at 1, got $version ($schema: $description)" }
        require(description.isNotBlank()) { "Migration $schema v$version needs a description" }
    }

    override fun toString() = "$schema v$version ($description)"
}

/**
 * A [SchemaMigration] that runs [statements] in order. The statements are kept as data so tests
 * can check them; prefer this over a hand-written [SchemaMigration.body].
 */
class SqlSchemaMigration(
    schema: String,
    version: Int,
    description: String,
    val statements: List<String>,
) : SchemaMigration(schema, version, description, { statements.forEach { exec(it) } }) {
    init {
        require(statements.isNotEmpty()) { "Migration $schema v$version has no statements" }
    }
}

fun sqlMigration(schema: String, version: Int, description: String, vararg statements: String) =
    SqlSchemaMigration(schema, version, description, statements.toList())

/** Quoting helpers for the raw SQL of migrations (PostgreSQL). */
object PostgresSql {
    /** Quotes [value] as a PostgreSQL string literal. */
    fun literal(value: String) = "'" + value.replace("'", "''") + "'"

    /** Quotes [name] as a PostgreSQL identifier. */
    fun identifier(name: String) = "\"" + name.replace("\"", "\"\"") + "\""

    /** `"schema"."table"`. */
    fun qualified(schema: String, table: String) = identifier(schema) + "." + identifier(table)

    /**
     * The quoted, schema-qualified name of a schema-qualified Exposed [table], e.g.
     * `"surf-core"."surf_players"`. Needs no transaction, so migrations can be built eagerly; the
     * table names of the microservice are lowercase already, as PostgreSQL stores them.
     */
    fun qualified(table: Table) = qualified(
        checkNotNull(table.schemaName) { "Table ${table.tableName} is not schema-qualified" },
        table.tableName.substringAfterLast('.')
    )
}
