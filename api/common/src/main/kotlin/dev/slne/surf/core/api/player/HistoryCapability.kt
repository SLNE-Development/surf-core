package dev.slne.surf.core.api.player

import dev.slne.surf.core.api.player.history.ip.IpAddressHistory
import dev.slne.surf.core.api.player.history.name.NameHistory
import dev.slne.surf.core.api.player.history.texture.TextureHistory
import java.time.OffsetDateTime
import java.util.*

/**
 * What the network remembers about a player, online or not: stored by the microservice and read
 * over RPC, so every call suspends. See [SurfHistoryApi].
 */
interface HistoryCapability {
    val uuid: UUID

    /** When this player joined the network for the first time, `null` if they never did. */
    suspend fun firstSeen(): OffsetDateTime? = SurfHistoryApi.firstSeen(uuid)

    /** When this player was last seen: now while online, otherwise when they left; `null` if never. */
    suspend fun lastSeen(): OffsetDateTime? = SurfHistoryApi.lastSeen(uuid)

    /**
     * The name this player is known by: their current name while online, otherwise the last name
     * they joined with, and as the last resort Mojang's answer. `null` if nobody knows the player.
     */
    suspend fun lastKnownName(): String? = SurfHistoryApi.lastKnownName(uuid)

    /** The names this player has joined with. */
    suspend fun nameHistory(): NameHistory = SurfHistoryApi.nameHistory(uuid)

    /** The IP addresses this player has joined from. */
    suspend fun ipHistory(): IpAddressHistory = SurfHistoryApi.ipHistory(uuid)

    /** The skins this player has joined with. */
    suspend fun textureHistory(): TextureHistory = SurfHistoryApi.textureHistory(uuid)
}
