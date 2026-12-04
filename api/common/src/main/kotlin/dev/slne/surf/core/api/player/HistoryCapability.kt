package dev.slne.surf.core.api.player

import dev.slne.surf.core.api.player.history.ip.IpAddressHistory
import dev.slne.surf.core.api.player.history.name.NameHistory
import dev.slne.surf.core.api.player.history.texture.TextureHistory
import java.time.OffsetDateTime
import java.util.*
import dev.slne.surf.core.api.server.KnownSurfServer
import dev.slne.surf.core.api.SurfCoreApi

/**
 * What the network remembers about a player, online or not: stored by the microservice and read
 * over RPC, so every call suspends. See [SurfHistoryApi].
 */
public interface HistoryCapability {
    public val uuid: UUID

    /** When this player joined the network for the first time, `null` if they never did. */
    public suspend fun firstSeen(): OffsetDateTime? = SurfHistoryApi.firstSeen(uuid)

    /**
     * When this player was last seen: now while online, otherwise when they last joined or left;
     * `null` if never. This tells anybody that a vanished player is online; whatever is shown to a
     * player uses the variant with a viewer.
     */
    public suspend fun lastSeen(): OffsetDateTime? = SurfHistoryApi.lastSeen(uuid)

    /**
     * [lastSeen] as [viewer] may learn it: for an online player [viewer] may not see (vanished,
     * see [dev.slne.surf.core.api.SurfCoreApi.canSee]) the stored time of their last join or leave,
     * as for an offline player, instead of "now".
     */
    public suspend fun lastSeen(viewer: PlayerViewer): OffsetDateTime? = SurfHistoryApi.lastSeen(uuid, viewer)

    /**
     * The name this player is known by: their current name while online, otherwise the last name
     * they joined with, and as the last resort Mojang's answer. `null` if nobody knows the player.
     */
    public suspend fun lastKnownName(): String? = SurfHistoryApi.lastKnownName(uuid)

    /**
     * Whether this player ever joined the network (they are online, or the network has a record
     * of them). `SurfCoreApi.player(uuid)` accepts any uuid; this tells whether it belongs to a
     * player of the network.
     */
    public suspend fun hasPlayedBefore(): Boolean = SurfHistoryApi.hasPlayedBefore(uuid)

    /**
     * The name of the backend server this player is on now, or the one they were on when they
     * left last; `null` if not known. Like [lastSeen] without a viewer, this tells where a
     * vanished player is. Look the server up with `SurfCoreApi.knownServer(name)` (also when it
     * is not running) or `SurfCoreApi.server(name)`.
     */
    public suspend fun lastServerName(): String? = SurfHistoryApi.lastServerName(uuid)

    /**
     * [lastServerName] as an entry of the persistent server catalog (also for a server that is not
     * running), `null` if not known.
     */
    public suspend fun lastServer(): KnownSurfServer? = lastServerName()?.let { SurfCoreApi.knownServer(it) }

    /** The names this player has joined with. */
    public suspend fun nameHistory(): NameHistory = SurfHistoryApi.nameHistory(uuid)

    /** The IP addresses this player has joined from. */
    public suspend fun ipHistory(): IpAddressHistory = SurfHistoryApi.ipHistory(uuid)

    /** The skins this player has joined with. */
    public suspend fun textureHistory(): TextureHistory = SurfHistoryApi.textureHistory(uuid)
}
