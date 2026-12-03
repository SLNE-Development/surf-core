package dev.slne.surf.core.microservice.deathmessages

import dev.slne.surf.core.core.common.deathmessages.rpc.DeathQuery
import dev.slne.surf.core.core.common.deathmessages.rpc.DeathRecord
import dev.slne.surf.core.core.common.deathmessages.rpc.DeathRpcService
import dev.slne.surf.core.microservice.deathmessages.table.DeathsTable
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.Column
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.ExpressionWithColumnType
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.Op
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.ResultRow
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.SortOrder
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.and
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.between
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.eq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.greater
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.inList
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.isNull
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.less
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.lessEq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.minus
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.or
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.plus
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.times
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.statements.api.ExposedBlob
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.deleteWhere
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.insert
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.select
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.selectAll
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import java.time.OffsetDateTime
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
                it[server] = death.server?.take(64)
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

    override suspend fun findDeaths(query: DeathQuery): List<DeathRecord> = suspendTransaction {
        val columns = if (query.withItems) DeathsTable.columns else DeathsTable.columns - DeathsTable.lostItems
        DeathsTable.select(columns)
            .where(condition(query))
            .orderBy(DeathsTable.diedAt to SortOrder.DESC)
            .limit(query.limit.coerceIn(1, DeathQuery.MAX_LIMIT))
            .map { it.toRecord(withItems = query.withItems) }
            .toList()
    }

    /** Deletes the deaths before [before]; returns how many. */
    suspend fun deleteBefore(before: OffsetDateTime): Int = suspendTransaction {
        DeathsTable.deleteWhere { DeathsTable.diedAt less before }
    }

    /** The WHERE of [findDeaths]: every filter of [query] the database can apply. */
    private fun condition(query: DeathQuery): Op<Boolean> {
        var condition: Op<Boolean> = Op.TRUE
        query.playerUuid?.let { condition = condition and (DeathsTable.playerId eq it) }
        query.server?.let { server ->
            val own = DeathsTable.server eq server
            condition = condition and if (query.legacyWorlds.isEmpty()) {
                own
            } else {
                own or (DeathsTable.server.isNull() and (DeathsTable.worldId inList query.legacyWorlds))
            }
        }
        query.worldUuid?.let { condition = condition and (DeathsTable.worldId eq it) }
        query.after?.let { condition = condition and (DeathsTable.diedAt greater it) }
        query.radius?.let { radius ->
            val (x, y, z) = Triple(query.centerX, query.centerY, query.centerZ)
            // the box can use plain comparisons, the sphere cuts its corners
            condition = condition and
                    (DeathsTable.x.between(x - radius, x + radius)) and
                    (DeathsTable.y.between(y - radius, y + radius)) and
                    (DeathsTable.z.between(z - radius, z + radius)) and
                    (squared(DeathsTable.x, x) + squared(DeathsTable.y, y) + squared(DeathsTable.z, z) lessEq radius * radius)
        }
        return condition
    }

    private fun squared(column: Column<Double>, center: Double): ExpressionWithColumnType<Double> {
        val delta = column - center
        return delta * delta
    }

    private fun worldCondition(worldUuid: UUID?): Op<Boolean> =
        if (worldUuid == null) Op.TRUE else DeathsTable.worldId eq worldUuid

    private fun ResultRow.toRecord(withItems: Boolean = true) = DeathRecord(
        deathUuid = this[DeathsTable.deathId],
        playerUuid = this[DeathsTable.playerId],
        worldUuid = this[DeathsTable.worldId],
        x = this[DeathsTable.x],
        y = this[DeathsTable.y],
        z = this[DeathsTable.z],
        diedAt = this[DeathsTable.diedAt],
        reason = this[DeathsTable.reason],
        keepInventory = this[DeathsTable.isKeepInventory],
        lostItems = if (withItems) base64Encoder.encodeToString(this[DeathsTable.lostItems].bytes) else "",
        server = this[DeathsTable.server],
    )

    /** The most deaths one lookup returns, as the plugin did. */
    private const val MAX_RECENT = DeathQuery.MAX_LIMIT
}
