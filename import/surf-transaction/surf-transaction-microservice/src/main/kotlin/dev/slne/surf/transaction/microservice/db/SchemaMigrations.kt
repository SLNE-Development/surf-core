package dev.slne.surf.transaction.microservice.db

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.Column
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.ExposedR2dbcException
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.SchemaUtils
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import dev.slne.surf.transaction.microservice.db.currency.CurrencyTable

/**
 * Idempotent schema migrations for databases created by an older version.
 *
 * [SchemaUtils.create] only creates missing tables, so columns added to an existing table later
 * are added here. Only `ADD COLUMN` statements for the columns listed in [addedColumns] are ever
 * executed; other schema differences Exposed may detect are ignored on purpose. Running the
 * migration again (or on several microservice instances) does nothing once the columns exist.
 */
internal object SchemaMigrations {
    private val log = logger()

    /**
     * Columns added to existing tables after their first release. Each must be nullable or have
     * a default so that existing rows stay valid.
     */
    private val addedColumns: List<Column<*>>
        get() = listOf(
            CurrencyTable.enabled,
            CurrencyTable.transferable
        )

    suspend fun migrate() {
        try {
            addMissingColumns()
        } catch (cause: ExposedR2dbcException) {
            // Another instance may have added the same column concurrently; re-evaluate once.
            log.atWarning()
                .withCause(cause)
                .log("Schema migration failed, retrying once")
            addMissingColumns()
        }
    }

    private suspend fun addMissingColumns() = suspendTransaction {
        val columns = addedColumns
        val tables = columns.map(Column<*>::table).distinct().toTypedArray()
        val missingColumnStatements = SchemaUtils.addMissingColumnsStatements(*tables)
        val statements = addColumnStatements(missingColumnStatements, columns.map(Column<*>::ddl))

        for (statement in statements) {
            log.atInfo().log("Applying schema migration: %s", statement)
            exec(statement)
        }
    }

    /**
     * Selects the `ADD COLUMN` statements to run: the DDL of every column in [columnDdl] whose
     * statements are all reported as missing by [missingColumnStatements] (the output of
     * [SchemaUtils.addMissingColumnsStatements]). Statements for other differences are dropped.
     */
    fun addColumnStatements(
        missingColumnStatements: Collection<String>,
        columnDdl: List<List<String>>
    ): List<String> {
        val missing = missingColumnStatements.toSet()

        return columnDdl
            .filter { ddl -> ddl.isNotEmpty() && ddl.all(missing::contains) }
            .flatten()
            .distinct()
    }
}
