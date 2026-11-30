package dev.slne.surf.core.microservice.player.repository

import dev.slne.surf.core.api.player.history.name.NameHistory
import dev.slne.surf.core.api.player.history.name.NameHistoryEntry
import dev.slne.surf.core.microservice.player.table.SurfPlayerNameHistoriesTable
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.eq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.insert
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.selectAll
import java.time.OffsetDateTime
import java.util.*
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList

/** Names players joined with. Every function must be called inside a transaction. */
object SurfPlayerNameHistoryRepository {
    /** Adds [name] unless it is already the latest entry of the player. */
    suspend fun addIfChanged(uuid: UUID, name: String, now: OffsetDateTime) {
        if (getNameHistory(uuid).getCurrentName() == name) return

        SurfPlayerNameHistoriesTable.insert {
            it[playerUuid] = uuid
            it[this.name] = name
            it[lastSeen] = now
        }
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
