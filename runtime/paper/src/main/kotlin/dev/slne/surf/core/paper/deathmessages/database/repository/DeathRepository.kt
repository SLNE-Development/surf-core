package dev.slne.surf.core.paper.deathmessages.database.repository

import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.deathmessages.rpc.deathRpcService
import dev.slne.surf.core.core.common.deathmessages.rpc.DeathQuery
import dev.slne.surf.core.core.common.deathmessages.rpc.DeathRecord
import dev.slne.surf.core.paper.deathmessages.database.Death
import java.util.*
import org.bukkit.inventory.ItemStack

/**
 * The recorded deaths, stored by the microservice ([deathRpcService]); this maps them to and from
 * item stacks.
 */
object DeathRepository {
    private val base64Encoder = Base64.getEncoder()
    private val base64Decoder = Base64.getDecoder()

    suspend fun findLastDeath(playerUuid: UUID): Death? =
        deathRpcService.findLastDeath(playerUuid)?.toDeath()

    suspend fun findDeathByUuid(deathUuid: UUID): Death? =
        deathRpcService.findDeath(deathUuid)?.toDeath()

    /** The deaths matching [query], filtered by the database, without inventories unless asked for. */
    suspend fun findDeaths(query: DeathQuery): List<Death> =
        deathRpcService.findDeaths(query).map { it.toDeath() }

    /** Saves [death], recorded on this server. */
    suspend fun saveDeath(death: Death): Death {
        deathRpcService.saveDeath(death.toRecord())
        return death
    }

    /** A random id; the table's unique index on it rejects the (practically impossible) clash. */
    fun createDeathUuid(): UUID = UUID.randomUUID()

    private fun Death.toRecord() = DeathRecord(
        deathUuid = deathUuid,
        playerUuid = playerUuid,
        worldUuid = worldUuid,
        x = x,
        y = y,
        z = z,
        diedAt = diedAt,
        reason = reason,
        keepInventory = isKeepInventory,
        lostItems = base64Encoder.encodeToString(serializeItems(deathInventory)),
        server = server ?: ConfigStore.identity.server,
    )

    private fun DeathRecord.toDeath() = Death(
        playerUuid = playerUuid,
        deathUuid = deathUuid,
        worldUuid = worldUuid,
        x = x,
        y = y,
        z = z,
        server = server,
        diedAt = diedAt,
        reason = reason,
        isKeepInventory = keepInventory,
        deathInventory = if (lostItems.isEmpty()) emptyArray() else deserializeItems(base64Decoder.decode(lostItems)),
    )

    private fun serializeItems(items: Array<ItemStack?>): ByteArray {
        val array = Array(items.size) { i -> items[i] ?: ItemStack.empty() }
        return ItemStack.serializeItemsAsBytes(array)
    }

    private fun deserializeItems(bytes: ByteArray): Array<ItemStack?> =
        ItemStack.deserializeItemsFromBytes(bytes)
            .map { it as ItemStack? }
            .toTypedArray()
}
