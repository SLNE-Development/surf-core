package dev.slne.surf.core.microservice.player.table

import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.database.columns.nativeUuid
import dev.slne.surf.database.columns.time.offsetDateTime
import dev.slne.surf.database.table.AuditableLongIdTable

/** Indexed by `(surf_player_uuid, last_seen DESC)`, see [PlayerMigrations] v1. */
object SurfPlayerNameHistoriesTable : AuditableLongIdTable("${CoreSchemas.core}.surf_player_name_history") {
    val playerUuid = nativeUuid("surf_player_uuid").references(SurfPlayersTable.uuid)
    val name = varchar("name", 16)
    val lastSeen = offsetDateTime("last_seen")
}
