package dev.slne.surf.core.microservice.player.table

import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.core.microservice.db.migration.PostgresSql
import dev.slne.surf.core.microservice.db.migration.sqlMigration

/**
 * Versioned migrations of the player registry and histories in the core schema
 * ([CoreSchemas.core]); see `docs/schema-migrations.md`. Registered in
 * [dev.slne.surf.core.microservice.db.migration.CoreMigrations].
 *
 * Other modules share the core schema (config store, translations, commandcontrol), so versions
 * are unique across all of them; [dev.slne.surf.core.microservice.db.migration.MigrationPlan.validate]
 * checks that.
 */
object PlayerMigrations {
    private val players get() = PostgresSql.qualified(SurfPlayersTable)
    private val nameHistory get() = PostgresSql.qualified(SurfPlayerNameHistoriesTable)
    private val ipHistory get() = PostgresSql.qualified(SurfPlayerIpAddressHistoriesTable)
    private val textureHistory get() = PostgresSql.qualified(SurfPlayerTexturesHistoriesTable)

    val all = listOf(
        sqlMigration(
            CoreSchemas.core, 1, "player histories by player and last_seen, players by lower(name)",
            // recordJoin reads the latest history entry of the joining player (DB-03); PostgreSQL
            // does not index foreign keys on its own.
            "CREATE INDEX IF NOT EXISTS surf_player_name_history_player_last_seen_idx " +
                    "ON $nameHistory (surf_player_uuid, last_seen DESC)",
            "CREATE INDEX IF NOT EXISTS surf_player_ip_address_history_player_last_seen_idx " +
                    "ON $ipHistory (surf_player_uuid, last_seen DESC)",
            "CREATE INDEX IF NOT EXISTS surf_player_textures_history_player_last_seen_idx " +
                    "ON $textureHistory (surf_player_uuid, last_seen DESC)",
            // findByName filters on lower(name) and takes the most recently seen match (PSE-18).
            "CREATE INDEX IF NOT EXISTS surf_players_lower_name_last_seen_idx " +
                    "ON $players (lower(name), last_seen DESC NULLS LAST)",
        ),
    )
}
