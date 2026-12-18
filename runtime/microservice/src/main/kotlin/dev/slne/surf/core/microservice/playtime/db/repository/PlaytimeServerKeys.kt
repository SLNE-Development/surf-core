package dev.slne.surf.core.microservice.playtime.db.repository

import dev.slne.surf.core.microservice.playtime.db.table.PlaytimePayoutsTable
import dev.slne.surf.core.microservice.playtime.db.table.PlaytimeSessionsTable
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.and
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.eq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.isNotNull
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.isNull
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.deleteWhere
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.selectAll
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.update
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.toList

/**
 * Maps the playtime rows written before 3.1, which name a server by its display name, to the
 * server's stable name (SPV-04). Legacy rows are those with `server_id IS NULL`
 * ([dev.slne.surf.core.microservice.playtime.db.PlaytimeMigrations] version 3).
 *
 * Called when a backend server registers in the server catalog with its name and current display
 * name, inside that transaction. Rules:
 *
 * - Sessions with that display name get the name. If several servers share a display name, the
 *   first of them to register gets all its legacy rows (the old data cannot tell them apart).
 * - A legacy payout mark is moved to the name; if the player already has a mark of that kind on
 *   the name (paid since 3.1), the higher mark is kept and the legacy row is deleted.
 * - Rows of display names no server registers with any more stay unmapped and keep counting under
 *   their display name; map them by hand (`docs/schema-migrations.md`, "SPV-04").
 */
object PlaytimeServerKeys {
    suspend fun mapLegacy(name: String, displayName: String) {
        PlaytimeSessionsTable.update({
            PlaytimeSessionsTable.serverId.isNull() and (PlaytimeSessionsTable.serverName eq displayName)
        }) {
            it[serverName] = name
            it[serverId] = name
        }

        val legacyPayouts = PlaytimePayoutsTable.selectAll()
            .where(PlaytimePayoutsTable.serverId.isNull() and (PlaytimePayoutsTable.serverName eq displayName))
            .toList()

        for (legacy in legacyPayouts) {
            val legacyId = legacy[PlaytimePayoutsTable.id]
            val player = legacy[PlaytimePayoutsTable.playerUuid]
            val kind = legacy[PlaytimePayoutsTable.kind]
            val paid = legacy[PlaytimePayoutsTable.paidSeconds]

            val current = PlaytimePayoutsTable.selectAll()
                .where(
                    PlaytimePayoutsTable.serverId.isNotNull() and
                            (PlaytimePayoutsTable.serverName eq name) and
                            (PlaytimePayoutsTable.playerUuid eq player) and
                            (PlaytimePayoutsTable.kind eq kind)
                )
                .firstOrNull()

            if (current == null) {
                PlaytimePayoutsTable.update({ PlaytimePayoutsTable.id eq legacyId }) {
                    it[serverName] = name
                    it[serverId] = name
                }
            } else {
                if (paid > current[PlaytimePayoutsTable.paidSeconds]) {
                    PlaytimePayoutsTable.update({ PlaytimePayoutsTable.id eq current[PlaytimePayoutsTable.id] }) {
                        it[paidSeconds] = paid
                    }
                }
                PlaytimePayoutsTable.deleteWhere { PlaytimePayoutsTable.id eq legacyId }
            }
        }
    }
}
