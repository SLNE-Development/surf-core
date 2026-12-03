package dev.slne.surf.core.microservice.deathmessages.table

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.vendors.PostgreSQLDialect
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.vendors.currentDialect
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.TransactionManager

private val log = logger()

/**
 * The SQL that brings an existing `death_deaths` table up to date: the `server` column and the
 * indexes of the searches. Every statement is idempotent. Kept free of database access so it can
 * be unit-tested.
 */
class DeathsTableMigrationSql(schema: String, private val table: String = "death_deaths") {
    private val qualified = identifier(schema) + "." + identifier(table)

    val statements: List<String> = listOf(
        "ALTER TABLE $qualified ADD COLUMN IF NOT EXISTS server varchar(64)",
        index("player_died_at", "player_uuid, died_at DESC"),
        index("server_died_at", "server, died_at DESC"),
        index("world_died_at", "world_uuid, died_at DESC"),
        index("died_at", "died_at"),
    )

    private fun index(suffix: String, columns: String) =
        "CREATE INDEX IF NOT EXISTS ${identifier("${table}_$suffix")} ON $qualified ($columns)"

    companion object {
        /** Quotes [name] as a PostgreSQL identifier. */
        fun identifier(name: String) = "\"" + name.replace("\"", "\"\"") + "\""
    }
}

/** Adds what [DeathsTableMigrationSql] lists. Runs on every start inside the startup transaction. */
object DeathsTableMigration {
    suspend fun migrate() {
        if (currentDialect !is PostgreSQLDialect) return
        val schema = checkNotNull(DeathsTable.schemaName) { "DeathsTable is not schema-qualified" }
        val sql = DeathsTableMigrationSql(schema, DeathsTable.nameInDatabaseCaseUnquoted())
        val transaction = TransactionManager.current()
        sql.statements.forEach { transaction.exec(it) }
        log.atFine().log("death_deaths is up to date")
    }
}
