package dev.slne.surf.core.microservice.transaction.db

import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.core.microservice.transaction.db.currency.CurrencyTable
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SchemaMigrationsTest {
    /** The currencies table as PostgreSQL addresses it, e.g. `"surf-transaction".currencies`. */
    private val currencies = "\"${CoreSchemas.transaction}\".currencies"

    private val addEnabled = "ALTER TABLE $currencies ADD enabled BOOLEAN DEFAULT TRUE NOT NULL"
    private val addTransferable =
        "ALTER TABLE $currencies ADD transferable BOOLEAN DEFAULT TRUE NOT NULL"
    private val modifyOther = "ALTER TABLE $currencies MODIFY COLUMN symbol VARCHAR(16) NOT NULL"

    @Test
    fun `the migrated currencies table lives in the transaction schema`() {
        assertEquals(CoreSchemas.transaction, CurrencyTable.schemaName)
        assertEquals("${CoreSchemas.transaction}.currencies", CurrencyTable.tableName)
    }

    @Test
    fun `missing declared columns are added`() {
        assertEquals(
            listOf(addEnabled, addTransferable),
            SchemaMigrations.addColumnStatements(
                missingColumnStatements = listOf(addTransferable, addEnabled),
                columnDdl = listOf(listOf(addEnabled), listOf(addTransferable))
            )
        )
    }

    @Test
    fun `existing columns are not added again`() {
        assertEquals(
            listOf(addTransferable),
            SchemaMigrations.addColumnStatements(
                missingColumnStatements = listOf(addTransferable),
                columnDdl = listOf(listOf(addEnabled), listOf(addTransferable))
            )
        )
        assertEquals(
            emptyList<String>(),
            SchemaMigrations.addColumnStatements(
                missingColumnStatements = emptyList(),
                columnDdl = listOf(listOf(addEnabled), listOf(addTransferable))
            )
        )
    }

    @Test
    fun `other schema differences are never applied`() {
        assertEquals(
            listOf(addTransferable),
            SchemaMigrations.addColumnStatements(
                missingColumnStatements = listOf(modifyOther, addTransferable),
                columnDdl = listOf(listOf(addTransferable))
            )
        )
    }

    @Test
    fun `a column is only added when all of its statements are missing`() {
        assertEquals(
            emptyList<String>(),
            SchemaMigrations.addColumnStatements(
                missingColumnStatements = listOf(addTransferable),
                columnDdl = listOf(listOf(addTransferable, "CREATE INDEX x ON currencies (y)"))
            )
        )
    }
}
