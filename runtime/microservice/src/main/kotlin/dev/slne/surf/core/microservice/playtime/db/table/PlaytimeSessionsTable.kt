package dev.slne.surf.core.microservice.playtime.db.table

import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.database.columns.nativeUuid
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.dao.id.LongIdTable
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.javatime.datetime

/**
 * The stored playtime sessions. [serverName] is the server's stable name since 3.1 (SPV-04); rows
 * written before name the server by its display name and have no [serverId] until the server
 * registers in the catalog, which maps them ([dev.slne.surf.core.microservice.playtime.db.repository.PlaytimeServerKeys]).
 */
object PlaytimeSessionsTable : LongIdTable("${CoreSchemas.playtime}.playtime_sessions") {
    val sessionUuid = nativeUuid("session_uuid").uniqueIndex()
    val playerUuid = nativeUuid("playtime_player_id")

    /** The server's stable name (legacy rows: its display name, see [serverId]). */
    val serverName = varchar("server_name", 255)

    /**
     * The server's stable name, set on every row written since 3.1 and on legacy rows once mapped;
     * `null` marks a legacy row whose [serverName] is a display name. Added by
     * [dev.slne.surf.core.microservice.playtime.db.PlaytimeMigrations] version 3.
     */
    val serverId = varchar("server_id", 255).nullable()
    val serverCategory = varchar("server_category", 255)
    val startTime = datetime("start_time")
    val endTime = datetime("end_time")

    init {
        index("idx_playtime_sessions_player_server", false, playerUuid, serverName)
        index("idx_playtime_sessions_player_category", false, playerUuid, serverCategory)
    }
}
