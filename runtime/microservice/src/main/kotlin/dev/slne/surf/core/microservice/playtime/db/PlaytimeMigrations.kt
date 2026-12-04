package dev.slne.surf.core.microservice.playtime.db

import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.core.microservice.db.migration.PostgresSql
import dev.slne.surf.core.microservice.db.migration.sqlMigration
import dev.slne.surf.core.microservice.playtime.db.table.PlaytimePayoutsTable
import dev.slne.surf.core.microservice.playtime.db.table.PlaytimeSessionsTable

/**
 * Versioned migrations of the playtime schema ([CoreSchemas.playtime]); see
 * `docs/schema-migrations.md`. Registered in [dev.slne.surf.core.microservice.db.migration.CoreMigrations].
 */
object PlaytimeMigrations {
    private val payouts get() = PostgresSql.qualified(PlaytimePayoutsTable)
    private val sessions get() = PostgresSql.qualified(PlaytimeSessionsTable)

    val all = listOf(
        // SPV-01: the paid-out playtime per player, server and payout kind. createTables already
        // creates the table from PlaytimePayoutsTable; the statements match it, so they only do
        // something on a database whose table was dropped by hand.
        sqlMigration(
            CoreSchemas.playtime, 1, "playtime_payouts: paid-out playtime per player, server and kind",
            "CREATE TABLE IF NOT EXISTS $payouts (" +
                    "id BIGSERIAL PRIMARY KEY, " +
                    "player_uuid uuid NOT NULL, " +
                    "server_name VARCHAR(255) NOT NULL, " +
                    "kind VARCHAR(32) NOT NULL, " +
                    "paid_seconds BIGINT NOT NULL)",
            "CREATE UNIQUE INDEX IF NOT EXISTS ${PlaytimePayoutsTable.PLAYER_SERVER_KIND_INDEX} " +
                    "ON $payouts (player_uuid, server_name, kind)",
        ),
        // SPV-13: the playtime per player of a time window (top lists, PlaytimeFilter) selects by
        // end_time > from; without an index that was a full scan of all sessions.
        sqlMigration(
            CoreSchemas.playtime, 2, "playtime_sessions: index by end_time",
            "CREATE INDEX IF NOT EXISTS playtime_sessions_end_time_idx ON $sessions (end_time)",
        ),
    )
}
