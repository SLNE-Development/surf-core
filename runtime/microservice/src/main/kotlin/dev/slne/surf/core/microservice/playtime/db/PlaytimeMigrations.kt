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
        // SPV-04: sessions and payouts are keyed by the server's stable name instead of its display
        // name. server_id NULL marks the rows written before (server_name holds a display name);
        // also rows a not yet updated server writes after this migration. They are mapped when the
        // server registers in the catalog (PlaytimeServerKeys.mapLegacy); the partial indexes keep
        // that lookup cheap. Adding a nullable column without default rewrites nothing.
        sqlMigration(
            CoreSchemas.playtime, 3, "playtime sessions and payouts: server_id (stable server name)",
            "ALTER TABLE $sessions ADD COLUMN IF NOT EXISTS server_id VARCHAR(255)",
            "ALTER TABLE $payouts ADD COLUMN IF NOT EXISTS server_id VARCHAR(255)",
            "CREATE INDEX IF NOT EXISTS playtime_sessions_legacy_server_idx " +
                    "ON $sessions (server_name) WHERE server_id IS NULL",
            "CREATE INDEX IF NOT EXISTS playtime_payouts_legacy_server_idx " +
                    "ON $payouts (server_name) WHERE server_id IS NULL",
        ),
    )
}
