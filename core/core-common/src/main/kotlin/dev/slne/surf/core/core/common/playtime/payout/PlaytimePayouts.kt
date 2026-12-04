package dev.slne.surf.core.core.common.playtime.payout

import kotlinx.serialization.Serializable

/**
 * The kinds of playtime payouts. Each kind has its own paid-out mark per player and server, so
 * the paycheck and the event coin payout can use different intervals.
 */
@Serializable
enum class PlaytimePayoutKind {
    PAYCHECK,
    EVENT_COIN,
}

/**
 * The payout rule, shared by the client (which counts) and the microservice (which stores the
 * paid-out mark).
 *
 * A payout is due for every whole interval of playtime on a server. The microservice stores per
 * player, server and [PlaytimePayoutKind] the playtime in seconds up to which they were paid (the
 * *mark*, always a multiple of the interval it was paid with). A payout is due once the counted
 * playtime reaches an interval boundary above the mark; claiming it moves the mark to that
 * boundary, so rejoining, switching servers or a failed tick can neither repeat nor skip it.
 */
object PlaytimePayouts {
    /** [intervalMinutes] in seconds; intervals below one minute count as one minute. */
    fun intervalSeconds(intervalMinutes: Long): Long = intervalMinutes.coerceAtLeast(1) * 60L

    /**
     * The interval boundary (in seconds of playtime) that is due for a player who played
     * [playtimeSeconds] and was paid up to [markSeconds], or `null` if nothing is due. Only the
     * latest boundary is returned: missed intervals are not paid out in a row.
     */
    fun dueBoundary(playtimeSeconds: Long, markSeconds: Long, intervalSeconds: Long): Long? {
        require(intervalSeconds > 0) { "intervalSeconds must be positive, got $intervalSeconds" }

        val reached = Math.floorDiv(playtimeSeconds, intervalSeconds)
        val paid = Math.floorDiv(markSeconds, intervalSeconds)

        return if (reached > paid) reached * intervalSeconds else null
    }

    /**
     * The mark of a player who has no stored mark yet and played [playtimeSeconds]: the last
     * interval boundary they already passed, so introducing the mark (or enabling a payout kind)
     * pays nothing retroactively and the next payout comes at the next boundary.
     */
    fun initialMark(playtimeSeconds: Long, intervalSeconds: Long): Long {
        require(intervalSeconds > 0) { "intervalSeconds must be positive, got $intervalSeconds" }

        return Math.floorDiv(playtimeSeconds.coerceAtLeast(0), intervalSeconds) * intervalSeconds
    }
}
