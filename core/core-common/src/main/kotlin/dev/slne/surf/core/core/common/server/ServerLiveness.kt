package dev.slne.surf.core.core.common.server

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * When a registry entry counts as alive (PSE-04). Every server and proxy rewrites its whole entry
 * every [HEARTBEAT_INTERVAL] (which also restores it after Redis lost it, PSE-12).
 *
 * - Readers (server lists, `/hub`, `getServerWithLeastPlayers`, proxy redistribution) leave out
 *   entries whose heartbeat is older than [OFFLINE_AFTER].
 * - After [REAP_AFTER] the entry is removed and the sessions the node owned are closed (PSE-05).
 *
 * The heartbeat is a timestamp of the writer's clock compared with the reader's clock: the hosts
 * must be time-synchronised (NTP); a skew of a few seconds is covered by the margins.
 */
object ServerLiveness {
    val HEARTBEAT_INTERVAL: Duration = 5.seconds
    val OFFLINE_AFTER: Duration = 30.seconds
    val REAP_AFTER: Duration = 90.seconds

    /** Whether an entry with [heartbeatAt] counts as alive at [now] (both epoch milliseconds). */
    fun isAlive(heartbeatAt: Long, now: Long) = now - heartbeatAt < OFFLINE_AFTER.inWholeMilliseconds

    /** Whether an entry with [heartbeatAt] is to be removed at [now]. */
    fun isDead(heartbeatAt: Long, now: Long) = now - heartbeatAt >= REAP_AFTER.inWholeMilliseconds
}
