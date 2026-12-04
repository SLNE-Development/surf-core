package dev.slne.surf.core.microservice.playtime.db.table

import dev.slne.surf.core.core.common.playtime.payout.PlaytimePayoutKind
import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.database.columns.nativeUuid
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.dao.id.LongIdTable

/**
 * The paid-out playtime per player, server and payout kind (see
 * [dev.slne.surf.core.core.common.playtime.payout.PlaytimePayouts]). Added by
 * [dev.slne.surf.core.microservice.playtime.db.PlaytimeMigrations] version 1.
 */
object PlaytimePayoutsTable : LongIdTable("${CoreSchemas.playtime}.playtime_payouts") {
    const val PLAYER_SERVER_KIND_INDEX = "playtime_payouts_player_server_kind_idx"

    val playerUuid = nativeUuid("player_uuid")
    /** The server's stable name (legacy rows: its display name, see [serverId]). */
    val serverName = varchar("server_name", 255)

    /**
     * The server's stable name on rows written since 3.1 (SPV-04); `null` marks a legacy row whose
     * [serverName] is a display name. Added by
     * [dev.slne.surf.core.microservice.playtime.db.PlaytimeMigrations] version 3.
     */
    val serverId = varchar("server_id", 255).nullable()
    val kind = enumerationByName<PlaytimePayoutKind>("kind", 32)

    /** The playtime on [serverName] in seconds up to which [playerUuid] was paid. */
    val paidSeconds = long("paid_seconds")

    init {
        uniqueIndex(PLAYER_SERVER_KIND_INDEX, playerUuid, serverName, kind)
    }
}
