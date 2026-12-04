package dev.slne.surf.core.microservice.transaction.db

import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.core.microservice.transaction.db.account.AccountTable
import dev.slne.surf.core.microservice.transaction.db.currency.CurrencyTable
import dev.slne.surf.core.microservice.transaction.db.transaction.table.TransactionTable
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.ReferenceOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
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

    @Test
    fun `the ledger foreign keys restrict deletes under the names version 2 gives them`() {
        val keys = mapOf(
            TransactionTable.sender to TransactionTable.SENDER_FK,
            TransactionTable.receiver to TransactionTable.RECEIVER_FK,
            TransactionTable.currency to TransactionTable.CURRENCY_FK,
        )

        for ((column, name) in keys) {
            val foreignKey = checkNotNull(column.foreignKey) { "${column.name} has no foreign key" }
            assertEquals(ReferenceOption.RESTRICT, foreignKey.deleteRule, column.name)
            assertEquals(name, foreignKey.customFkName, column.name)
        }
    }

    @Test
    fun `version 2 replaces the cascading ledger foreign keys`() {
        val migration = TransactionMigrations.all.single { it.version == 2 }
        val sql = migration.statements.single()

        assertEquals(CoreSchemas.transaction, migration.schema)
        assertTrue(sql.startsWith("DO \$migration\$"), sql)
        assertTrue("con.contype = 'f'" in sql, sql)
        assertTrue("AND con.conname NOT IN ('${TransactionTable.SENDER_FK}', " +
                "'${TransactionTable.RECEIVER_FK}', '${TransactionTable.CURRENCY_FK}')" in sql, sql)
        for (name in listOf(TransactionTable.SENDER_FK, TransactionTable.RECEIVER_FK, TransactionTable.CURRENCY_FK)) {
            assertTrue("ADD CONSTRAINT \"$name\"" in sql, sql)
        }
        assertEquals(3, Regex("ON DELETE RESTRICT").findAll(sql).count(), sql)
        assertTrue("REFERENCES \"${CoreSchemas.transaction}\".\"accounts\" (id)" in sql, sql)
        assertTrue("REFERENCES $currencies (id)" in sql, sql)
        assertTrue("CASCADE ON DELETE" !in sql.replace("ON UPDATE CASCADE ON DELETE RESTRICT", ""), sql)
    }

    @Test
    fun `version 3 makes the account id unique under the name the table object uses`() {
        val migration = TransactionMigrations.all.single { it.version == 3 }

        assertEquals(
            listOf(
                "CREATE UNIQUE INDEX IF NOT EXISTS accounts_account_id_key ON " +
                        "\"${CoreSchemas.transaction}\".\"accounts\" (account_id)"
            ),
            migration.statements
        )
        assertEquals("accounts_account_id_key", AccountTable.ACCOUNT_ID_INDEX)
    }

    @Test
    fun `version 4 adds a covering index for the balance sum`() {
        val migration = TransactionMigrations.all.single { it.version == 4 }

        assertEquals(
            listOf(
                "CREATE INDEX IF NOT EXISTS transactions_balance_idx ON " +
                        "\"${CoreSchemas.transaction}\".\"transactions\" " +
                        "(receiver_account, currency, state) INCLUDE (amount, expires_at)"
            ),
            migration.statements
        )
        val columns = TransactionTable.columns.map { it.name }
        listOf("receiver_account", "currency", "state", "amount", "expires_at").forEach {
            assertTrue(it in columns, "transactions has no column $it")
        }
    }
}
