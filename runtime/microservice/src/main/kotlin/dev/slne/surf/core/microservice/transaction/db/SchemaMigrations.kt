package dev.slne.surf.core.microservice.transaction.db

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.microservice.transaction.db.currency.CurrencyTable
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.Column
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.SchemaUtils
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.TransactionManager

/**
 * Idempotent schema migrations for databases created by an older version.
 *
 * [SchemaUtils.create] only creates missing tables, so columns added to an existing table later
 * are added here. Only `ADD COLUMN` statements for the columns listed in [addedColumns] are ever
 * executed; other schema differences Exposed may detect are ignored on purpose. Running the
 * migration again does nothing once the columns exist.
 *
 * The tables are schema-qualified (see [dev.slne.surf.core.microservice.CoreSchemas.transaction]),
 * so Exposed inspects and alters the table in the transaction schema, e.g.
 * `"surf-transaction".currencies`.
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

    /**
     * Adds the missing [addedColumns]. Must be called inside a transaction: it runs in the shared
     * bootstrap transaction of [dev.slne.surf.core.microservice.CoreMicroservice], right after the
     * tables were created.
     */
    suspend fun migrate() {
        val transaction = TransactionManager.current()
        val columns = addedColumns
        val tables = columns.map(Column<*>::table).distinct().toTypedArray()
        val missingColumnStatements = SchemaUtils.addMissingColumnsStatements(*tables)
        val statements = addColumnStatements(missingColumnStatements, columns.map(Column<*>::ddl))

        for (statement in statements) {
            log.atInfo().log("Applying schema migration: %s", statement)
            transaction.exec(statement)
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
