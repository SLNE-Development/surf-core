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
}

/**
 * One recorded death, platform independent: the Paper side maps it to its `Death` with a Bukkit
 * location and item stacks. [lostItems] are the items as serialized by Paper's
 * `ItemStack.serializeItemsAsBytes`, Base64 encoded.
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
)
