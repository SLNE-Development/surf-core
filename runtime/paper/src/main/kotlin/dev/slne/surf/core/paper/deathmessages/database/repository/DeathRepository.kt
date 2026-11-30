package dev.slne.surf.core.paper.deathmessages.database.repository

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.api.paper.extensions.server
import dev.slne.surf.core.core.client.deathmessages.rpc.deathRpcService
import dev.slne.surf.core.core.common.deathmessages.rpc.DeathRecord
import dev.slne.surf.core.paper.deathmessages.database.Death
import java.util.*
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.inventory.ItemStack

/**
 * The recorded deaths, stored by the microservice ([deathRpcService]); this maps them to and from
 * Bukkit locations and item stacks.
 */
object DeathRepository {
    private val log = logger()
    private val base64Encoder = Base64.getEncoder()
    private val base64Decoder = Base64.getDecoder()

    /** The most deaths one lookup without a player returns, as before. */
    private const val DEFAULT_RECENT_AMOUNT = 500

    suspend fun findLastDeath(playerUuid: UUID): Death? =
        deathRpcService.findLastDeath(playerUuid)?.toDeath()

    suspend fun findHistory(playerUuid: UUID, worldId: UUID? = null): List<Death> =
        deathRpcService.findHistory(playerUuid, worldId).map { it.toDeath() }

    suspend fun findDeathByUuid(deathUuid: UUID): Death? =
        deathRpcService.findDeath(deathUuid)?.toDeath()

    suspend fun deleteDeath(deathUuid: UUID): Boolean =
        deathRpcService.deleteDeath(deathUuid)

    suspend fun findAll(worldId: UUID? = null, amount: Int = DEFAULT_RECENT_AMOUNT): List<Death> =
        deathRpcService.findRecent(worldId, amount).map { it.toDeath() }

    suspend fun saveDeath(death: Death): Death {
        deathRpcService.saveDeath(death.toRecord())
        return death
    }

    /** A random id; the table's unique index on it rejects the (practically impossible) clash. */
    fun createDeathUuid(): UUID = UUID.randomUUID()

    private fun Death.toRecord() = DeathRecord(
        deathUuid = deathUuid,
        playerUuid = playerUuid,
        worldUuid = location.world.uid,
        x = location.x,
        y = location.y,
        z = location.z,
        diedAt = diedAt,
        reason = reason,
        keepInventory = isKeepInventory,
        lostItems = base64Encoder.encodeToString(serializeItems(deathInventory)),
    )

    private fun DeathRecord.toDeath(): Death {
        val world = Bukkit.getWorld(worldUuid)

        if (world == null) {
            log.atWarning().log("Death record %s references unknown world %s", deathUuid, worldUuid)
        }

        return Death(
            playerUuid = playerUuid,
            deathUuid = deathUuid,
            location = Location(world ?: server.worlds.first(), x, y, z),
            diedAt = diedAt,
            reason = reason,
            isKeepInventory = keepInventory,
            deathInventory = deserializeItems(base64Decoder.decode(lostItems)),
        )
    }

    private fun serializeItems(items: Array<ItemStack?>): ByteArray {
        val array = Array(items.size) { i -> items[i] ?: ItemStack.empty() }
        return ItemStack.serializeItemsAsBytes(array)
    }

    private fun deserializeItems(bytes: ByteArray): Array<ItemStack?> =
        ItemStack.deserializeItemsFromBytes(bytes)
            .map { it as ItemStack? }
            .toTypedArray()
}
