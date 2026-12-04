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

    /**
     * When this player was last seen: now while online, otherwise when they last joined or left;
     * `null` if never. This tells anybody that a vanished player is online; whatever is shown to a
     * player uses the variant with a viewer.
     */
    suspend fun lastSeen(): OffsetDateTime? = SurfHistoryApi.lastSeen(uuid)

    /**
     * [lastSeen] as [viewer] may learn it: for an online player [viewer] may not see (vanished,
     * see [dev.slne.surf.core.api.SurfCoreApi.canSee]) the stored time of their last join or leave,
     * as for an offline player, instead of "now".
     */
    suspend fun lastSeen(viewer: PlayerViewer): OffsetDateTime? = SurfHistoryApi.lastSeen(uuid, viewer)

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
