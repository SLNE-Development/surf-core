package dev.slne.surf.core.api.player

import dev.slne.surf.api.core.util.requiredService
import dev.slne.surf.core.api.player.history.ip.IpAddressHistory
import dev.slne.surf.core.api.player.history.name.NameHistory
import dev.slne.surf.core.api.player.history.texture.TextureHistory
import java.time.OffsetDateTime
import java.util.*

private val instance = requiredService<SurfHistoryApi>()

/**
 * The stored records of players, by uuid. Prefer [HistoryCapability] on a [SurfPlayer].
 */
interface SurfHistoryApi {
    suspend fun firstSeen(uuid: UUID): OffsetDateTime?
    suspend fun lastSeen(uuid: UUID): OffsetDateTime?
    suspend fun lastKnownName(uuid: UUID): String?
    suspend fun nameHistory(uuid: UUID): NameHistory
    suspend fun ipHistory(uuid: UUID): IpAddressHistory
    suspend fun textureHistory(uuid: UUID): TextureHistory

    companion object : SurfHistoryApi by instance {
        val INSTANCE: SurfHistoryApi get() = instance
    }
}
