package dev.slne.surf.core.microservice.deathmessages

import dev.slne.surf.core.core.common.deathmessages.rpc.DeathRecord
import dev.slne.surf.core.core.common.deathmessages.rpc.DeathRpcService
import dev.slne.surf.core.microservice.deathmessages.table.DeathsTable
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.Op
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.ResultRow
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.SortOrder
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.and
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.eq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.statements.api.ExposedBlob
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.deleteWhere
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.insert
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.selectAll
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import java.util.*
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList

/** [DeathRpcService] on [DeathsTable]. */
object DeathRepository : DeathRpcService {
    private val base64Encoder = Base64.getEncoder()
    private val base64Decoder = Base64.getDecoder()

    override suspend fun saveDeath(death: DeathRecord) {
        suspendTransaction {
            DeathsTable.insert {
                it[deathId] = death.deathUuid
                it[playerId] = death.playerUuid
                it[worldId] = death.worldUuid
                it[x] = death.x
                it[y] = death.y
                it[z] = death.z
                it[diedAt] = death.diedAt
                it[reason] = death.reason
                it[isKeepInventory] = death.keepInventory
                it[lostItems] = ExposedBlob(base64Decoder.decode(death.lostItems))
            }
        }
    }

    override suspend fun findLastDeath(playerUuid: UUID): DeathRecord? = suspendTransaction {
        DeathsTable.selectAll()
            .where(DeathsTable.playerId eq playerUuid)
            .orderBy(DeathsTable.id, SortOrder.DESC)
            .limit(1)
            .firstOrNull()
            ?.toRecord()
    }

    override suspend fun findHistory(playerUuid: UUID, worldUuid: UUID?): List<DeathRecord> = suspendTransaction {
        DeathsTable.selectAll()
            .where((DeathsTable.playerId eq playerUuid) and worldCondition(worldUuid))
            .orderBy(DeathsTable.id, SortOrder.DESC)
            .map { it.toRecord() }
            .toList()
    }

    override suspend fun findDeath(deathUuid: UUID): DeathRecord? = suspendTransaction {
        DeathsTable.selectAll()
            .where(DeathsTable.deathId eq deathUuid)
            .firstOrNull()
            ?.toRecord()
    }

    override suspend fun findRecent(worldUuid: UUID?, limit: Int): List<DeathRecord> = suspendTransaction {
        DeathsTable.selectAll()
            .where(worldCondition(worldUuid))
            .orderBy(DeathsTable.diedAt to SortOrder.DESC)
            .limit(limit.coerceIn(1, MAX_RECENT))
            .map { it.toRecord() }
            .toList()
    }

    override suspend fun deleteDeath(deathUuid: UUID): Boolean = suspendTransaction {
        DeathsTable.deleteWhere { DeathsTable.deathId eq deathUuid } > 0
    }

    private fun worldCondition(worldUuid: UUID?): Op<Boolean> =
        if (worldUuid == null) Op.TRUE else DeathsTable.worldId eq worldUuid

    private fun ResultRow.toRecord() = DeathRecord(
        deathUuid = this[DeathsTable.deathId],
        playerUuid = this[DeathsTable.playerId],
        worldUuid = this[DeathsTable.worldId],
        x = this[DeathsTable.x],
        y = this[DeathsTable.y],
        z = this[DeathsTable.z],
        diedAt = this[DeathsTable.diedAt],
        reason = this[DeathsTable.reason],
        keepInventory = this[DeathsTable.isKeepInventory],
        lostItems = base64Encoder.encodeToString(this[DeathsTable.lostItems].bytes),
    )

    /** The most deaths one lookup returns, as the plugin did. */
    private const val MAX_RECENT = 500
}
