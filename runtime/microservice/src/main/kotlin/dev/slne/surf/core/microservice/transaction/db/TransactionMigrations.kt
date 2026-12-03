package dev.slne.surf.core.microservice.transaction.db

import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.core.microservice.db.migration.PostgresSql
import dev.slne.surf.core.microservice.db.migration.sqlMigration
import dev.slne.surf.core.microservice.transaction.db.currency.CurrencyTable

/**
 * Versioned migrations of the transaction schema ([CoreSchemas.transaction]); see
 * `docs/schema-migrations.md`. Registered in [dev.slne.surf.core.microservice.db.migration.CoreMigrations].
 */
object TransactionMigrations {
    private val currencies get() = PostgresSql.qualified(CurrencyTable)

    val all = listOf(
        // Formerly applied on every start by SchemaMigrations; databases that already have the
        // columns only get the version row.
        sqlMigration(
            CoreSchemas.transaction, 1, "currencies: add enabled and transferable",
            "ALTER TABLE $currencies ADD COLUMN IF NOT EXISTS enabled BOOLEAN DEFAULT TRUE NOT NULL",
            "ALTER TABLE $currencies ADD COLUMN IF NOT EXISTS transferable BOOLEAN DEFAULT TRUE NOT NULL",
        ),
    )
}
