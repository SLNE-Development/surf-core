package dev.slne.surf.core.core.client.player

import dev.slne.surf.core.core.common.player.PlayerSession
import java.time.OffsetDateTime
import java.util.*
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration

/**
 * The decisions of a proxy's periodic session repair (Velocity `SurfPlayerSyncTask`), as pure
 * functions so they can be tested.
 */
object ProxySessionSync {
    /**
     * Sessions younger than this are never treated as stale: a player in the middle of logging in
     * has a stored session before Velocity lists them as connected (PSE-07).
     */
    val GRACE: Duration = 30.seconds

    /**
     * The shared sessions that claim to be on [proxyName] but that this proxy does not track
     * ([trackedSessionIds], the sessions it opened and has not closed, logins in progress
     * included), and that are older than [GRACE] at [now].
     */
    fun staleSessions(
        shared: Collection<PlayerSession>,
        proxyName: String,
        trackedSessionIds: Set<UUID>,
        now: OffsetDateTime,
    ): List<PlayerSession> {
        val cutoff = now.minus(GRACE.toJavaDuration())
        return shared.filter {
            it.currentProxyName == proxyName && it.sessionId !in trackedSessionIds && it.connectedSince.isBefore(cutoff)
        }
    }
}
