package dev.slne.surf.core.microservice.player.table

import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.database.columns.inet
import dev.slne.surf.database.columns.nativeUuid
import dev.slne.surf.database.columns.time.offsetDateTime
import dev.slne.surf.database.table.AuditableLongIdTable

/** Indexed by `(surf_player_uuid, last_seen DESC)`, see [PlayerMigrations] v1. */
object SurfPlayerIpAddressHistoriesTable :
    AuditableLongIdTable("${CoreSchemas.core}.surf_player_ip_address_history") {
    val playerUuid = nativeUuid("surf_player_uuid").references(SurfPlayersTable.uuid)
    val ipAddress = inet("ip_address")
    val lastSeen = offsetDateTime("last_seen")
}
