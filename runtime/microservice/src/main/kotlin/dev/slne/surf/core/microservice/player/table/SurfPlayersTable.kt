package dev.slne.surf.core.microservice.player.table

import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.database.columns.nativeUuid
import dev.slne.surf.database.columns.time.offsetDateTime
import dev.slne.surf.database.table.AuditableLongIdTable

/**
 * Every player that ever joined the network (formerly surf-core's microservice, same schema and
 * table). Clan joins it for member activity. Name lookups use the `lower(name)` index of
 * [PlayerMigrations] v1.
 */
object SurfPlayersTable : AuditableLongIdTable("${CoreSchemas.core}.surf_players") {
    val uuid = nativeUuid("uuid").uniqueIndex()
    val name = varchar("name", 16).nullable()
    val firstSeen = offsetDateTime("first_seen").nullable()
    val lastSeen = offsetDateTime("last_seen").nullable()
    val latestServer = varchar("latest_server", 50).nullable()
    val latestProxy = varchar("latest_proxy", 50).nullable()
}
