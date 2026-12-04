package dev.slne.surf.core.microservice.player.repository

import dev.slne.surf.core.api.player.history.name.NameHistory
import dev.slne.surf.core.api.player.history.name.NameHistoryEntry
import dev.slne.surf.core.microservice.player.table.SurfPlayerNameHistoriesTable
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.SortOrder
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.eq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.insert
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.select
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.selectAll
import java.time.OffsetDateTime
import java.util.*
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList

/** Names players joined with. Every function must be called inside a transaction. */
object SurfPlayerNameHistoryRepository {
    /** Adds [name] unless it is already the latest entry of the player. */
    suspend fun addIfChanged(uuid: UUID, name: String, now: OffsetDateTime) {
        if (latestName(uuid) == name) return

        SurfPlayerNameHistoriesTable.insert {
            it[playerUuid] = uuid
            it[this.name] = name
            it[lastSeen] = now
        }
    }

    /**
     * The most recently seen name of the player, as [NameHistory.getCurrentName] would pick it,
     * read with the `(surf_player_uuid, last_seen)` index instead of loading the whole history.
     */
    private suspend fun latestName(uuid: UUID): String? = with(SurfPlayerNameHistoriesTable) {
        select(name)
            .where(playerUuid eq uuid)
            .orderBy(lastSeen to SortOrder.DESC, id to SortOrder.DESC)
            .limit(1)
            .firstOrNull()
            ?.get(name)
    }

    suspend fun getNameHistory(uuid: UUID): NameHistory {
        val entries = SurfPlayerNameHistoriesTable.selectAll()
            .where(SurfPlayerNameHistoriesTable.playerUuid eq uuid).map {
                NameHistoryEntry(
                    name = it[SurfPlayerNameHistoriesTable.name],
                    lastSeen = it[SurfPlayerNameHistoriesTable.lastSeen]
                )
            }.toList()

        return NameHistory(entries)
    }
}
