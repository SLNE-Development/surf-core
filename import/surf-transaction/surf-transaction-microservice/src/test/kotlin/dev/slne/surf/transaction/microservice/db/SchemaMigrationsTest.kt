package dev.slne.surf.transaction.microservice.db

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SchemaMigrationsTest {
    private val addEnabled = "ALTER TABLE currencies ADD enabled BOOLEAN DEFAULT TRUE NOT NULL"
    private val addTransferable =
        "ALTER TABLE currencies ADD transferable BOOLEAN DEFAULT TRUE NOT NULL"
    private val modifyOther = "ALTER TABLE currencies MODIFY COLUMN symbol VARCHAR(16) NOT NULL"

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
