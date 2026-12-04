package dev.slne.surf.core.microservice.playtime.streak

import java.time.LocalDate

/**
 * A login streak: [current] consecutive login days ending at [lastLogin] (`null` if the player
 * never logged in).
 */
data class StreakState(val current: Int, val lastLogin: LocalDate?)

/**
 * The login streak rules, as pure functions of the login days, the streak pauses and the day of
 * the login. A day counts as a login day if a stored session started on it; paused days without a
 * login neither break nor count toward a streak.
 */
object LoginStreaks {
    /**
     * The streak ending at [from]: the consecutive login days counted backwards from [from],
     * skipping paused days. `0` if [from] is no login day.
     */
    fun count(
        loginDates: Set<LocalDate>,
        pauses: List<ClosedRange<LocalDate>>,
        from: LocalDate
    ): Int {
        if (loginDates.isEmpty()) return 0

        val earliestLogin = loginDates.min()
        var streak = 0
        var expected = from

        while (!expected.isBefore(earliestLogin)) {
            when {
                expected in loginDates -> {
                    streak++
                    expected = expected.minusDays(1)
                }

                pauses.any { expected in it } -> expected = expected.minusDays(1)

                else -> break
            }
        }

        return streak
    }

    /**
     * Whether a streak whose last login was [lastLogin] is still running on [today]: the last
     * login was today or yesterday, or every day in between is paused.
     */
    fun isRunning(lastLogin: LocalDate, today: LocalDate, pauses: List<ClosedRange<LocalDate>>): Boolean =
        !today.isAfter(lastLogin.plusDays(1)) || isGapBridged(pauses, lastLogin, today)

    /**
     * The streak after a login on [today]: kept on the same day, extended the day after the last
     * login (or after a gap that is paused completely), reset to one day otherwise. A [today]
     * before the last login (a clock or time zone difference) leaves the streak unchanged.
     */
    fun advance(stored: StreakState, today: LocalDate, pauses: List<ClosedRange<LocalDate>>): StreakState {
        val lastLogin = stored.lastLogin ?: return StreakState(1, today)

        return when {
            today.isBefore(lastLogin) -> stored
            today.isEqual(lastLogin) -> stored.copy(current = stored.current.coerceAtLeast(1))
            isRunning(lastLogin, today, pauses) -> StreakState(stored.current + 1, today)
            else -> StreakState(1, today)
        }
    }

    /**
     * The streak after a login on [today] of a player without a stored streak, calculated from
     * their stored [loginDates]: the streak up to their last login day before today, advanced by
     * today's login like [advance]. A session already stored today counts once.
     */
    fun firstLogin(loginDates: Set<LocalDate>, pauses: List<ClosedRange<LocalDate>>, today: LocalDate): StreakState {
        if (today in loginDates) {
            return StreakState(count(loginDates, pauses, today), today)
        }

        val lastBefore = loginDates.filter { it.isBefore(today) }.maxOrNull()
            ?: return StreakState(1, today)

        return advance(StreakState(count(loginDates, pauses, lastBefore), lastBefore), today, pauses)
    }

    /**
     * The streak to show for [stored] on [today]: its length while it is still running (a login
     * today would continue it), `0` once it expired.
     */
    fun currentOn(stored: StreakState, today: LocalDate, pauses: List<ClosedRange<LocalDate>>): Int {
        val lastLogin = stored.lastLogin ?: return 0

        return if (isRunning(lastLogin, today, pauses)) stored.current else 0
    }
}
