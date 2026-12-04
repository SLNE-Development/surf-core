package dev.slne.surf.core.microservice.db.migration

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.statements.StatementType
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.vendors.PostgreSQLDialect
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.vendors.currentDialect
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.R2dbcTransaction
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.TransactionManager
import kotlinx.coroutines.flow.toList

/**
 * Applies the versioned [SchemaMigration]s, see `docs/schema-migrations.md`.
 *
 * Every schema that has migrations gets a table `"<schema>".schema_version`
 * (`version`, `description`, `applied_at`). For each schema the runner reads the applied versions,
 * runs the missing migrations in ascending order and records each one. A migration and its
 * version row are committed together; if a migration fails, it is rolled back and startup aborts,
 * the earlier ones stay applied.
 *
 * The atomicity comes from an explicit `BEGIN`/`COMMIT` per migration ([atomically]), not from the
 * Exposed transaction: Exposed begins a database transaction only once per connection, so after
 * the first `commit()` of the bootstrap transaction every further statement autocommits on its own.
 *
 * Must be called inside the bootstrap transaction, after every module created its tables and
 * while [BootstrapLock] is held, so two instances starting at once cannot migrate concurrently.
 * PostgreSQL only: on other dialects nothing happens.
 */
object SchemaMigrationRunner {
    private val log = logger()

    /** Name of the per-schema version table. */
    const val VERSION_TABLE = "schema_version"

    suspend fun migrate(migrations: List<SchemaMigration>) {
        MigrationPlan.validate(migrations)
        if (migrations.isEmpty()) return

        if (currentDialect !is PostgreSQLDialect) {
            log.atWarning().log("Schema migrations skipped: they only support PostgreSQL")
            return
        }

        val transaction = TransactionManager.current()
        // Persist what createTables() left uncommitted (seeds), so a failing migration does not
        // roll it back.
        transaction.commit()

        for (schema in migrations.map(SchemaMigration::schema).distinct()) {
            migrateSchema(transaction, schema, migrations)
        }
    }

    private suspend fun migrateSchema(
        transaction: R2dbcTransaction,
        schema: String,
        migrations: List<SchemaMigration>,
    ) {
        val versionTable = PostgresSql.qualified(schema, VERSION_TABLE)
        transaction.exec(createVersionTable(schema))
        transaction.commit()

        val appliedDescriptions = transaction.exec(
            "SELECT version, description FROM $versionTable",
            explicitStatementType = StatementType.SELECT
        ) { row -> (row.get(0) as Number).toInt() to row.get(1).toString() }
            ?.toList().orEmpty().filterNotNull().toMap()
        val applied = appliedDescriptions.keys

        val plan = MigrationPlan.of(schema, migrations, applied, appliedDescriptions)

        for (migration in plan.renamed) {
            log.atSevere().log(
                "Schema %s: version %d is recorded as '%s', but this build's v%d is '%s'. It was NOT " +
                        "applied; probably two branches used the same number (docs/schema-migrations.md)",
                schema, migration.version, appliedDescriptions[migration.version],
                migration.version, migration.description
            )
        }

        if (plan.unknownApplied.isNotEmpty()) {
            log.atWarning().log(
                "Schema %s has migrations %s applied that this build does not know; it was migrated by a newer version",
                schema, plan.unknownApplied
            )
        }
        if (plan.outOfOrder.isNotEmpty()) {
            log.atWarning().log(
                "Schema %s: applying migrations below the highest applied version: %s",
                schema, plan.outOfOrder
            )
        }
        if (plan.pending.isEmpty()) {
            log.atInfo().log("Schema %s is up to date (version %d)", schema, applied.maxOrNull() ?: 0)
            return
        }

        for (migration in plan.pending) {
            log.atInfo().log("Applying schema migration %s", migration)
            atomically({ transaction.exec(it) }) {
                migration.body(transaction)
                transaction.exec(recordVersion(schema, migration))
            }
        }
        log.atInfo().log("Schema %s migrated to version %d", schema, plan.pending.last().version)
    }

    /**
     * Runs [block] inside its own database transaction, opened and closed with raw SQL through
     * [exec]: `BEGIN`, then [block], then `COMMIT`. If [block] fails, sends `ROLLBACK` (a failure
     * of the rollback itself is added as suppressed) and rethrows.
     *
     * Raw statements are needed because, after its first commit, the Exposed bootstrap transaction
     * leaves the connection in autocommit mode (see the class documentation). PostgreSQL accepts
     * `ROLLBACK` in an aborted transaction, so the connection is usable again afterwards, e.g. for
     * the unlock in [dev.slne.surf.core.microservice.db.BootstrapLock].
     */
    internal suspend fun <T> atomically(exec: suspend (String) -> Unit, block: suspend () -> T): T {
        exec("BEGIN")
        val result = try {
            block()
        } catch (failure: Throwable) {
            runCatching { exec("ROLLBACK") }.onFailure(failure::addSuppressed)
            throw failure
        }
        exec("COMMIT")
        return result
    }

    /** DDL of the version table of [schema]; idempotent. */
    fun createVersionTable(schema: String): String = """
        CREATE TABLE IF NOT EXISTS ${PostgresSql.qualified(schema, VERSION_TABLE)} (
            version     integer     PRIMARY KEY,
            description text        NOT NULL,
            applied_at  timestamptz NOT NULL DEFAULT now()
        )
    """.trimIndent()

    /** Records [migration] as applied in the version table of [schema]. */
    fun recordVersion(schema: String, migration: SchemaMigration): String =
        "INSERT INTO ${PostgresSql.qualified(schema, VERSION_TABLE)} (version, description) " +
                "VALUES (${migration.version}, ${PostgresSql.literal(migration.description)})"
}
