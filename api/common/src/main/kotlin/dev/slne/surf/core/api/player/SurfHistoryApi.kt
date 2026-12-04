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
public interface SurfHistoryApi {
    public suspend fun firstSeen(uuid: UUID): OffsetDateTime?
    /** See [HistoryCapability.lastSeen]; reveals that a vanished player is online. */
    public suspend fun lastSeen(uuid: UUID): OffsetDateTime?

    /** See [HistoryCapability.lastSeen] with a viewer: answers for a hidden player like for an offline one. */
    public suspend fun lastSeen(uuid: UUID, viewer: PlayerViewer): OffsetDateTime?
    public suspend fun lastKnownName(uuid: UUID): String?

    /** See [HistoryCapability.hasPlayedBefore]. */
    public suspend fun hasPlayedBefore(uuid: UUID): Boolean

    /** See [HistoryCapability.lastServerName]. */
    public suspend fun lastServerName(uuid: UUID): String?
    public suspend fun nameHistory(uuid: UUID): NameHistory
    public suspend fun ipHistory(uuid: UUID): IpAddressHistory
    public suspend fun textureHistory(uuid: UUID): TextureHistory

    public companion object : SurfHistoryApi by instance {
        public val INSTANCE: SurfHistoryApi get() = instance
    }
}
