package dev.slne.surf.core.velocity.server

import java.util.*

/**
 * Spreads the players of a stopping proxy over the other proxies, computed once before anyone is
 * sent: each player goes to the target with the most free places left at that point, so the
 * targets fill evenly and none goes over its capacity.
 */
object ProxyDistribution {
    /** A proxy that can take players: [free] places left. */
    data class Target(val name: String, val free: Int)

    /** The target proxy of each player, `null` for players no target has room for. */
    fun <P> assign(players: List<P>, targets: List<Target>): Map<P, String?> {
        val queue = PriorityQueue<IntArray>(compareByDescending<IntArray> { it[1] }.thenBy { it[0] })
        targets.forEachIndexed { index, target ->
            if (target.free > 0) queue.add(intArrayOf(index, target.free))
        }

        val assignment = LinkedHashMap<P, String?>(players.size)
        for (player in players) {
            val next = queue.poll()
            if (next == null) {
                assignment[player] = null
                continue
            }

            assignment[player] = targets[next[0]].name
            next[1]--
            if (next[1] > 0) queue.add(next)
        }
        return assignment
    }
}
