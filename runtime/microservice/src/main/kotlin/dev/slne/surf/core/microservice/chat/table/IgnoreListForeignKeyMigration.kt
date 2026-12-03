package dev.slne.surf.core.microservice.chat.table

import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.vendors.PostgreSQLDialect
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.vendors.currentDialect
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.TransactionManager

/** Quotes [value] as a PostgreSQL string literal. */
private fun sqlLiteral(value: String) = "'" + value.replace("'", "''") + "'"

/**
 * Drops the foreign keys a legacy schema left on [IgnoreListTable].
 *
 * [IgnoreListTable] declares none: a player can ignore any player by UUID. Databases created by
 * an older chat plugin still have `fk_chat_ignorelist_entries_target_uuid`, which points to a
 * player table surf-core no longer fills, so ignoring a player who is missing there fails.
 *
 * Safe to run on every startup: once the table has no foreign keys, it does nothing.
 */
suspend fun dropLegacyIgnoreListForeignKeys() {
    if (currentDialect !is PostgreSQLDialect) return

    val schema = sqlLiteral(
        checkNotNull(IgnoreListTable.schemaName) { "The ignore list table is not schema-qualified" }
    )
    val table = sqlLiteral(IgnoreListTable.nameInDatabaseCaseUnquoted())
    TransactionManager.current().exec(
        """
        DO ${'$'}migration${'$'}
        DECLARE
            legacy_constraint text;
        BEGIN
            FOR legacy_constraint IN
                SELECT con.conname
                FROM pg_constraint con
                JOIN pg_class rel ON rel.oid = con.conrelid
                JOIN pg_namespace nsp ON nsp.oid = rel.relnamespace
                WHERE con.contype = 'f'
                  AND nsp.nspname = $schema
                  AND rel.relname = $table
            LOOP
                RAISE NOTICE 'Dropping legacy foreign key %', legacy_constraint;
                EXECUTE format('ALTER TABLE %I.%I DROP CONSTRAINT %I', $schema, $table, legacy_constraint);
            END LOOP;
        END;
        ${'$'}migration${'$'};
        """.trimIndent()
    )
}
