package dev.slne.surf.core.paper.deathmessages.database.repository

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.api.paper.extensions.server
import dev.slne.surf.core.paper.deathmessages.database.Death
import dev.slne.surf.core.paper.deathmessages.database.tables.DeathsTable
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
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.inventory.ItemStack

object DeathRepository {
    suspend fun findLastDeath(playerUuid: UUID): Death? =
        suspendTransaction {
            DeathsTable
                .selectAll()
                .where(DeathsTable.playerId eq playerUuid)
                .orderBy(DeathsTable.id, SortOrder.DESC)
                .limit(1)
                .firstOrNull()
                ?.toDeath()
        }

    suspend fun findHistory(playerUuid: UUID, worldId: UUID? = null): List<Death> =
        suspendTransaction {
            val playerCondition = DeathsTable.playerId eq playerUuid
            val condition = if (worldId == null) {
                playerCondition
            } else {
                playerCondition.and(DeathsTable.worldId eq worldId)
            }

            DeathsTable
                .selectAll()
                .where(condition)
                .orderBy(DeathsTable.id, SortOrder.DESC)
                .map { it.toDeath() }
                .toList()
        }

    suspend fun findDeathByUuid(deathUuid: UUID): Death? =
        suspendTransaction {
            DeathsTable
                .selectAll()
                .where { DeathsTable.deathId eq deathUuid }
                .firstOrNull()
                ?.toDeath()
        }

    suspend fun findDeathByDeathUuid(deathUuid: UUID): Death? =
        findDeathByUuid(deathUuid)

    suspend fun deleteDeath(deathUuid: UUID): Int =
        suspendTransaction {
            DeathsTable.deleteWhere { DeathsTable.deathId eq deathUuid }
        }

    suspend fun findAll(worldId: UUID? = null, amount: Int = 500): List<Death> =
        suspendTransaction {
            val condition = worldId?.let { DeathsTable.worldId eq it }

            DeathsTable.selectAll()
                .let { query -> if (condition == null) query else query.where(condition) }
                .orderBy(DeathsTable.diedAt to SortOrder.DESC)
                .limit(amount)
                .map { it.toDeath() }
                .toList()
        }

    suspend fun saveDeath(death: Death): Death =
        suspendTransaction {
            DeathsTable.insert {
                it[deathId] = death.deathUuid
                it[playerId] = death.playerUuid
                it[worldId] = death.location.world.uid
                it[x] = death.location.x
                it[y] = death.location.y
                it[z] = death.location.z
                it[diedAt] = death.diedAt
                it[reason] = death.reason
                it[isKeepInventory] = death.isKeepInventory
                it[lostItems] = ExposedBlob(serializeItems(death.deathInventory))
            }
            death
        }

    suspend fun createUnusedDeathUuid(): UUID {
        var uuid: UUID
        do {
            uuid = UUID.randomUUID()
        } while (findDeathByUuid(uuid) != null)
        return uuid
    }

    private fun ResultRow.toDeath(): Death {
        val worldUuid = this[DeathsTable.worldId]
        val world = Bukkit.getWorld(worldUuid)

        if (world == null) {
            logger().atWarning().log(
                "Death record ${this[DeathsTable.deathId]} references unknown world $worldUuid"
            )
        }

        return Death(
            playerUuid = this[DeathsTable.playerId],
            deathUuid = this[DeathsTable.deathId],
            location = Location(
                world ?: server.worlds.first(),
                this[DeathsTable.x],
                this[DeathsTable.y],
                this[DeathsTable.z]
            ),
            diedAt = this[DeathsTable.diedAt],
            reason = this[DeathsTable.reason],
            isKeepInventory = this[DeathsTable.isKeepInventory],
            deathInventory = deserializeItems(this[DeathsTable.lostItems].bytes)
        )
    }

    private fun serializeItems(items: Array<ItemStack?>): ByteArray {
        val array = Array(items.size) { i -> items[i] ?: ItemStack.empty() }
        return ItemStack.serializeItemsAsBytes(array)
    }

    private fun deserializeItems(bytes: ByteArray): Array<ItemStack?> {
        return ItemStack.deserializeItemsFromBytes(bytes)
            .map { it as ItemStack? }
            .toTypedArray()
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        return true
    }

    override fun hashCode(): Int {
        return javaClass.hashCode()
    }
}