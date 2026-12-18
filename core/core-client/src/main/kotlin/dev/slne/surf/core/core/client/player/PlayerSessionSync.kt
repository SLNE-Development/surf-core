package dev.slne.surf.core.core.client.player

import dev.slne.surf.core.core.common.player.PlayerSession
import dev.slne.surf.core.core.common.player.PlayerSessionService
import java.util.*
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Makes [session] the stored session of its player, for the owner of the connection: stores it if
 * Redis lost it and overwrites a diverged copy of the same connection.
 *
 * @return `false` if Redis holds the session of another connection, which is left alone
 */
suspend fun PlayerSessionService.reassert(session: PlayerSession): Boolean {
    val stored = putIfAbsent(session) ?: return true
    if (stored.sessionId != session.sessionId) return false
    return stored == session || replace(stored, session)
}

/** Whether a backend server can rely on the session of a connecting player, see [awaitSession]. */
enum class SessionAvailability {
    /** The local copy holds the session Redis has. */
    READY,

    /** Redis has no session for the player. */
    MISSING_IN_REDIS,

    /** Redis has a session, but it did not reach the local copy in time. */
    NOT_SYNCED,
}

/**
 * Waits (at most [timeout]) until the local copy of the session map holds the session Redis has
 * for the player identified by [uuid]. Redis may have lost the session of a player who is still
 * connected to a proxy: [requestResync] then asks the proxies once to store their sessions again.
 */
suspend fun PlayerSessionService.awaitSession(
    uuid: UUID,
    timeout: Duration,
    requestResync: suspend () -> Unit,
): SessionAvailability {
    var outcome = SessionAvailability.MISSING_IN_REDIS
    var requested = false

    withTimeoutOrNull(timeout) {
        while (true) {
            val remote = findRemote(uuid)
            if (remote == null) {
                outcome = SessionAvailability.MISSING_IN_REDIS
                if (!requested) {
                    requested = true
                    requestResync()
                }
            } else if (find(uuid)?.sessionId == remote.sessionId) {
                outcome = SessionAvailability.READY
                break
            } else {
                outcome = SessionAvailability.NOT_SYNCED
            }
            delay(POLL_INTERVAL)
        }
    }

    return outcome
}

private val POLL_INTERVAL = 25.milliseconds
