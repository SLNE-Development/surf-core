package dev.slne.surf.core.launcher.server.ping

/**
 * Turns single ping results into state changes: the server counts as unreachable only after
 * [failureThreshold] failed pings in a row, and as reachable again after the next successful one.
 * Every state change is reported exactly once.
 */
class ReachabilityTracker(private val failureThreshold: Int) {
    init {
        require(failureThreshold >= 1) { "The failure threshold must be at least 1" }
    }

    enum class Transition { BECAME_UNREACHABLE, BECAME_REACHABLE }

    var consecutiveFailures = 0
        private set
    var unreachable = false
        private set

    fun record(reachable: Boolean): Transition? {
        if (reachable) {
            consecutiveFailures = 0
            if (unreachable) {
                unreachable = false
                return Transition.BECAME_REACHABLE
            }
            return null
        }

        consecutiveFailures++
        if (!unreachable && consecutiveFailures >= failureThreshold) {
            unreachable = true
            return Transition.BECAME_UNREACHABLE
        }
        return null
    }
}
