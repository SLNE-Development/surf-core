package dev.slne.surf.core.core.client.server

import dev.slne.surf.core.core.common.player.PlayerSession
import dev.slne.surf.core.core.common.server.ServerLiveness

/**
 * Decides which registry entries and which player sessions belong to a node that is gone
 * (PSE-04, PSE-05). Pure apart from remembering since when an owner has been missing; the caller
 * removes and closes.
 *
 * A node counts as gone if its heartbeat is older than [ServerLiveness.REAP_AFTER], or if it has
 * no registry entry at all for that long as observed by this node (a lost entry is rewritten by
 * the owner's next heartbeat, so a short gap after a Redis flush closes nothing). [ownName] is
 * never gone.
 *
 * Nothing is reaped while this node sees no other node alive ([trustsView]): then the problem is
 * more likely this node's clock or its stale copy of the registry than every other node being
 * dead, and reaping would close the sessions of players who are online. The cost: in a network of
 * two nodes the leftovers of a dead one wait for its restart (each node closes its own leftovers on
 * start).
 */
class RegistryReaper(private val ownName: String) {
    private val missingSince = HashMap<String, Long>()

    /** Whether this node's view of the registry is plausible enough to reap from it at [now]. */
    fun trustsView(heartbeats: Map<String, Long>, now: Long): Boolean =
        heartbeats.any { (name, heartbeatAt) -> name != ownName && ServerLiveness.isAlive(heartbeatAt, now) }

    /** The names of the registry entries to remove. */
    fun deadEntries(heartbeats: Map<String, Long>, now: Long): Set<String> =
        heartbeats.filter { (name, heartbeatAt) -> name != ownName && ServerLiveness.isDead(heartbeatAt, now) }.keys

    /** The sessions whose owner ([ownerOf]) is gone. */
    fun ghostSessions(sessions: Collection<PlayerSession>, heartbeats: Map<String, Long>, now: Long): List<PlayerSession> {
        val owners = sessions.mapNotNullTo(HashSet()) { ownerOf(it) }
        missingSince.keys.retainAll(owners)

        val gone = owners.filterTo(HashSet()) { owner ->
            if (owner == ownName) return@filterTo false
            val heartbeatAt = heartbeats[owner]
            if (heartbeatAt != null) {
                missingSince.remove(owner)
                ServerLiveness.isDead(heartbeatAt, now)
            } else {
                now - missingSince.getOrPut(owner) { now } >= ServerLiveness.REAP_AFTER.inWholeMilliseconds
            }
        }
        return sessions.filter { ownerOf(it) in gone }
    }

    companion object {
        /** The node that wrote [session]: its proxy, or its server on a standalone server. */
        fun ownerOf(session: PlayerSession): String? = session.currentProxyName ?: session.currentServerName
    }
}
