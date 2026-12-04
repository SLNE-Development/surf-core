package dev.slne.surf.core.api.server

import dev.slne.surf.core.api.SurfCoreApi
import java.time.OffsetDateTime

/**
 * A server or proxy the network knows, running or not: an entry of the persistent server catalog
 * kept by the microservice. Use it to name servers in historic data (playtime per server, the last
 * server of a player) after the server stopped; use [running] for the live state.
 *
 * @property name the stable identity of the server (`serverName` in its `config.yml`); every key
 *   surf-core stores per server (playtime, payouts, last server of a player) is this name
 * @property displayName the display name it registered with last (changing it changes only this)
 * @property category its group (category) when it registered last
 * @property isProxy whether it is a proxy
 * @property firstSeen when it registered for the first time (since 3.1)
 * @property lastSeen when it was last seen running (updated on start and every 10 minutes)
 */
public data class KnownSurfServer(
    val name: String,
    val displayName: String,
    val category: String,
    val isProxy: Boolean,
    val firstSeen: OffsetDateTime,
    val lastSeen: OffsetDateTime,
) {
    /** The live registry entry if the server is running now, `null` otherwise. */
    public fun running(): CommonSurfServer? = SurfCoreApi.commonServer(name)
}
