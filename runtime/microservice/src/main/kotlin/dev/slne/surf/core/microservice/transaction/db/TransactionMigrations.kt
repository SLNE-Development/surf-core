package dev.slne.surf.core.microservice.transaction.db

import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.core.microservice.db.migration.PostgresSql
import dev.slne.surf.core.microservice.db.migration.sqlMigration
import dev.slne.surf.core.microservice.transaction.db.account.AccountTable
import dev.slne.surf.core.microservice.transaction.db.currency.CurrencyTable
import dev.slne.surf.core.microservice.transaction.db.transaction.table.TransactionTable

/**
 * Versioned migrations of the transaction schema ([CoreSchemas.transaction]); see
 * `docs/schema-migrations.md`. Registered in [dev.slne.surf.core.microservice.db.migration.CoreMigrations].
 */
object TransactionMigrations {
    private val currencies get() = PostgresSql.qualified(CurrencyTable)
    private val accounts get() = PostgresSql.qualified(AccountTable)
    private val transactions get() = PostgresSql.qualified(TransactionTable)

    /** The ledger foreign keys of version 2: constraint name, column, referenced table. */
    private val ledgerForeignKeys
        get() = listOf(
            Triple(TransactionTable.SENDER_FK, "sender_account", accounts),
            Triple(TransactionTable.RECEIVER_FK, "receiver_account", accounts),
            Triple(TransactionTable.CURRENCY_FK, "currency", currencies),
        )

    val all = listOf(
        // Formerly applied on every start by SchemaMigrations; databases that already have the
        // columns only get the version row.
        sqlMigration(
            CoreSchemas.transaction, 1, "currencies: add enabled and transferable",
            "ALTER TABLE $currencies ADD COLUMN IF NOT EXISTS enabled BOOLEAN DEFAULT TRUE NOT NULL",
            "ALTER TABLE $currencies ADD COLUMN IF NOT EXISTS transferable BOOLEAN DEFAULT TRUE NOT NULL",
        ),
        sqlMigration(
            CoreSchemas.transaction, 2, "transactions: restrict deleting accounts and currencies",
            restrictLedgerForeignKeys(),
        ),
        // The non-unique index of the baseline stays; account ids are random UUIDs, so existing
        // data has no duplicates.
        sqlMigration(
            CoreSchemas.transaction, 3, "accounts: unique account id",
            "CREATE UNIQUE INDEX IF NOT EXISTS ${AccountTable.ACCOUNT_ID_INDEX} ON $accounts (account_id)",
        ),
        // Covers the balance sum (TransactionReader): every column it filters on or adds up, so
        // PostgreSQL can answer it from the index without reading each row. Exposed cannot declare
        // INCLUDE columns, so the index exists only here.
        sqlMigration(
            CoreSchemas.transaction, 4, "transactions: covering index for balances",
            "CREATE INDEX IF NOT EXISTS ${TransactionTable.BALANCE_INDEX} ON $transactions " +
                    "(receiver_account, currency, state) INCLUDE (amount, expires_at)",
        ),
    )

    /**
     * Replaces the `ON DELETE CASCADE` foreign keys of the ledger (whatever Exposed named them when
     * the table was created) with named `ON DELETE RESTRICT` ones. Foreign keys that already have
     * the new name are kept, so a fresh database, whose table object created them, is unchanged.
     */
    private fun restrictLedgerForeignKeys(): String {
        val schema = PostgresSql.literal(CoreSchemas.transaction)
        val table = PostgresSql.literal(TransactionTable.tableName.substringAfterLast('.'))
        val names = ledgerForeignKeys.joinToString(", ") { PostgresSql.literal(it.first) }
        val columns = ledgerForeignKeys.joinToString(", ") { PostgresSql.literal(it.second) }
        val additions = ledgerForeignKeys.joinToString("\n") { (name, column, referenced) ->
            """
            |    IF NOT EXISTS (
            |        SELECT 1 FROM pg_constraint con
            |        JOIN pg_class rel ON rel.oid = con.conrelid
            |        JOIN pg_namespace nsp ON nsp.oid = rel.relnamespace
            |        WHERE nsp.nspname = $schema AND rel.relname = $table AND con.conname = ${PostgresSql.literal(name)}
            |    ) THEN
            |        ALTER TABLE $transactions ADD CONSTRAINT ${PostgresSql.identifier(name)}
            |            FOREIGN KEY ($column) REFERENCES $referenced (id) ON UPDATE CASCADE ON DELETE RESTRICT;
            |    END IF;
            """.trimMargin()
        }

        return """
            |DO ${'$'}migration${'$'}
            |DECLARE
            |    old_constraint text;
            |BEGIN
            |    FOR old_constraint IN
            |        SELECT DISTINCT con.conname
            |        FROM pg_constraint con
            |        JOIN pg_class rel ON rel.oid = con.conrelid
            |        JOIN pg_namespace nsp ON nsp.oid = rel.relnamespace
            |        JOIN pg_attribute att ON att.attrelid = con.conrelid AND att.attnum = ANY (con.conkey)
            |        WHERE con.contype = 'f'
            |          AND nsp.nspname = $schema
            |          AND rel.relname = $table
            |          AND att.attname IN ($columns)
            |          AND con.conname NOT IN ($names)
            |    LOOP
            |        EXECUTE format('ALTER TABLE %I.%I DROP CONSTRAINT %I', $schema, $table, old_constraint);
            |    END LOOP;
            |$additions
            |END;
            |${'$'}migration${'$'}
        """.trimMargin()
    }
}
