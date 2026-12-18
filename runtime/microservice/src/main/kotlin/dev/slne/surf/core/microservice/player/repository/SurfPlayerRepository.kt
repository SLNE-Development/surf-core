package dev.slne.surf.core.microservice.player.repository

import dev.slne.surf.core.core.common.player.rpc.PlayerRecord
import dev.slne.surf.core.microservice.player.table.SurfPlayersTable
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.ResultRow
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.SortOrder
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.eq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.isNotNull
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.lowerCase
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.insert
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.select
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.selectAll
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.update
import java.time.OffsetDateTime
import java.util.*
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList

/** The player registry (`surf_players`). Every function must be called inside a transaction. */
object SurfPlayerRepository {
    suspend fun findByName(name: String): PlayerRecord? =
        SurfPlayersTable.selectAll()
            .where(SurfPlayersTable.name.lowerCase() eq name.lowercase())
            .orderBy(SurfPlayersTable.lastSeen, SortOrder.DESC_NULLS_LAST)
            .limit(1)
            .firstOrNull()
            ?.let(::toRecord)

    suspend fun findByUuid(uuid: UUID): PlayerRecord? =
        SurfPlayersTable.selectAll()
            .where(SurfPlayersTable.uuid eq uuid)
            .firstOrNull()
            ?.let(::toRecord)

    /** Whether the player identified by [uuid] ever joined the network. */
    suspend fun exists(uuid: UUID): Boolean =
        SurfPlayersTable.select(SurfPlayersTable.id)
            .where(SurfPlayersTable.uuid eq uuid)
            .limit(1)
            .firstOrNull() != null

    suspend fun knownNames(): List<String> =
        SurfPlayersTable.select(SurfPlayersTable.name)
            .where(SurfPlayersTable.name.isNotNull())
            .map { it[SurfPlayersTable.name]!! }
            .toList()

    /** Creates or updates the record of a player that joins now. */
    suspend fun recordJoin(uuid: UUID, name: String, server: String?, proxy: String?, now: OffsetDateTime) {
        val updated = SurfPlayersTable.update({ SurfPlayersTable.uuid eq uuid }) {
            it[this.name] = name
            it[lastSeen] = now
            if (server != null) it[latestServer] = server
            if (proxy != null) it[latestProxy] = proxy
        }

        if (updated == 0) {
            SurfPlayersTable.insert {
                it[this.uuid] = uuid
                it[this.name] = name
                it[firstSeen] = now
                it[lastSeen] = now
                it[latestServer] = server
                it[latestProxy] = proxy
            }
        }
    }

    /** Stores when the player left and where they were last. */
    suspend fun recordLeave(uuid: UUID, server: String?, proxy: String?, now: OffsetDateTime) {
        SurfPlayersTable.update({ SurfPlayersTable.uuid eq uuid }) {
            it[lastSeen] = now
            if (server != null) it[latestServer] = server
            if (proxy != null) it[latestProxy] = proxy
        }
    }

    private fun toRecord(row: ResultRow) = PlayerRecord(
        uuid = row[SurfPlayersTable.uuid],
        name = row[SurfPlayersTable.name],
        firstSeen = row[SurfPlayersTable.firstSeen],
        lastSeen = row[SurfPlayersTable.lastSeen],
        latestServer = row[SurfPlayersTable.latestServer],
        latestProxy = row[SurfPlayersTable.latestProxy],
    )
}
