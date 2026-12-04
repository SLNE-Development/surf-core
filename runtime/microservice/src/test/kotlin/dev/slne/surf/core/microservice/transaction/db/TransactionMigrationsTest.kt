package dev.slne.surf.core.microservice.transaction.db

import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.core.microservice.transaction.db.currency.CurrencyTable
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TransactionMigrationsTest {
    /** The currencies table as PostgreSQL addresses it, e.g. `"surf-transaction"."currencies"`. */
    private val currencies = "\"${CoreSchemas.transaction}\".\"currencies\""

    @Test
    fun `the migrated currencies table lives in the transaction schema`() {
        assertEquals(CoreSchemas.transaction, CurrencyTable.schemaName)
        assertEquals("${CoreSchemas.transaction}.currencies", CurrencyTable.tableName)
    }

    @Test
    fun `version 1 adds the currency flags unless they exist`() {
        val migration = TransactionMigrations.all.single { it.version == 1 }

        assertEquals(CoreSchemas.transaction, migration.schema)
        assertEquals(
            listOf(
                "ALTER TABLE $currencies ADD COLUMN IF NOT EXISTS enabled BOOLEAN DEFAULT TRUE NOT NULL",
                "ALTER TABLE $currencies ADD COLUMN IF NOT EXISTS transferable BOOLEAN DEFAULT TRUE NOT NULL",
            ),
            migration.statements
        )
    }
}
