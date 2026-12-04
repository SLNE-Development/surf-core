package dev.slne.surf.core.core.common.deathmessages.rpc

import dev.slne.surf.api.core.serializer.adventure.component.SerializableComponent
import dev.slne.surf.api.core.serializer.java.datetime.datetime.offset.SerializableOffsetDateTime
import dev.slne.surf.api.core.serializer.java.uuid.SerializableStringUUID
import dev.slne.surf.rabbitmq.api.rpc.RpcService
import java.util.*
import kotlinx.serialization.Serializable

/**
 * The recorded deaths of the deathmessages feature, stored by the microservice in
 * `"surf-death-messages".death_deaths`.
 */
@RpcService
interface DeathRpcService {
    suspend fun saveDeath(death: DeathRecord)

    /** The newest death of [playerUuid], or `null` if they never died. */
    suspend fun findLastDeath(playerUuid: UUID): DeathRecord?

    /** Every death of [playerUuid] (only in [worldUuid] if given), newest first. */
    suspend fun findHistory(playerUuid: UUID, worldUuid: UUID?): List<DeathRecord>

    suspend fun findDeath(deathUuid: UUID): DeathRecord?

    /** The newest [limit] deaths (only in [worldUuid] if given), newest first. */
    suspend fun findRecent(worldUuid: UUID?, limit: Int): List<DeathRecord>

    /** Removes the death [deathUuid]; `true` if it existed. */
    suspend fun deleteDeath(deathUuid: UUID): Boolean

    /**
     * The newest deaths matching [query] (at most [DeathQuery.MAX_LIMIT]), newest first, filtered
     * by the database. Without [DeathQuery.withItems] their [DeathRecord.lostItems] are empty.
     */
    suspend fun findDeaths(query: DeathQuery): List<DeathRecord>
}

/**
 * A search for deaths, see [DeathRpcService.findDeaths]. Every filter that is `null` is left out.
 *
 * @property server only deaths recorded on this server; deaths recorded before the server was
 *   stored (no server) count as this server's when they happened in one of [legacyWorlds]
 * @property after only deaths after this moment
 * @property radius only deaths within this distance of ([centerX], [centerY], [centerZ])
 * @property withItems whether the inventories are loaded (lists do not show them)
 */
@Serializable
data class DeathQuery(
    val playerUuid: SerializableStringUUID? = null,
    val server: String? = null,
    val legacyWorlds: List<SerializableStringUUID> = emptyList(),
    val worldUuid: SerializableStringUUID? = null,
    val after: SerializableOffsetDateTime? = null,
    val radius: Double? = null,
    val centerX: Double = 0.0,
    val centerY: Double = 0.0,
    val centerZ: Double = 0.0,
    val limit: Int = MAX_LIMIT,
    val withItems: Boolean = false,
) {
    companion object {
        /** The most deaths one search returns. */
        const val MAX_LIMIT = 500
    }
}

/**
 * One recorded death, platform independent: the Paper side maps it to its `Death` with a Bukkit
 * location and item stacks. [lostItems] are the items as serialized by Paper's
 * `ItemStack.serializeItemsAsBytes`, Base64 encoded (empty when not loaded). [server] is the
 * server it happened on; `null` for deaths recorded before it was stored.
 */
@Serializable
data class DeathRecord(
    val deathUuid: SerializableStringUUID,
    val playerUuid: SerializableStringUUID,
    val worldUuid: SerializableStringUUID,
    val x: Double,
    val y: Double,
    val z: Double,
    val diedAt: SerializableOffsetDateTime,
    val reason: SerializableComponent?,
    val keepInventory: Boolean,
    val lostItems: String,
    val server: String? = null,
)
