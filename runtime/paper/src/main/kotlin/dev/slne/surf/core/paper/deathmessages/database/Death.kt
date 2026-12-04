package dev.slne.surf.core.paper.deathmessages.database

import dev.slne.surf.core.core.client.config.ConfigStore
import java.time.OffsetDateTime
import java.util.*
import kotlin.math.floor
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.inventory.ItemStack

/**
 * One recorded death. Deaths of every Paper server share one table: [server] is where it happened
 * (`null` for deaths recorded before it was stored), [worldUuid] a world of that server.
 * [deathInventory] is empty when it was not loaded (lists).
 */
data class Death(
    val deathUuid: UUID,
    val playerUuid: UUID,
    val worldUuid: UUID,
    val x: Double,
    val y: Double,
    val z: Double,
    val server: String?,
    val diedAt: OffsetDateTime,
    val reason: Component?,
    val isKeepInventory: Boolean,
    val deathInventory: Array<ItemStack?>,
) {
    /**
     * The world of this death on this server; `null` when it happened on another server (or its
     * world no longer exists). A death without [server] counts as this server's when its world
     * exists here.
     */
    val world: World?
        get() = if (server == null || server == ConfigStore.identity.server) Bukkit.getWorld(worldUuid) else null

    /** Where the death happened, if that is on this server ([world]). */
    val location: Location? get() = world?.let { Location(it, x, y, z) }

    /** The block coordinates, `x y z`. */
    fun blockCoordinates(separator: String = " "): String =
        listOf(x, y, z).joinToString(separator) { floor(it).toInt().toString() }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as Death

        if (isKeepInventory != other.isKeepInventory) return false
        if (deathUuid != other.deathUuid) return false
        if (playerUuid != other.playerUuid) return false
        if (worldUuid != other.worldUuid || x != other.x || y != other.y || z != other.z) return false
        if (server != other.server) return false
        if (diedAt != other.diedAt) return false
        if (reason != other.reason) return false
        if (!deathInventory.contentEquals(other.deathInventory)) return false

        return true
    }

    override fun hashCode(): Int {
        var result = isKeepInventory.hashCode()
        result = 31 * result + deathUuid.hashCode()
        result = 31 * result + playerUuid.hashCode()
        result = 31 * result + Objects.hash(worldUuid, x, y, z, server)
        result = 31 * result + diedAt.hashCode()
        result = 31 * result + (reason?.hashCode() ?: 0)
        result = 31 * result + deathInventory.contentHashCode()
        return result
    }
}
