package dev.slne.surf.core.microservice.playtime.streak

import dev.slne.surf.core.api.playtime.session.PlaytimeStreakPause
import java.time.LocalDate

/**
 * Checks whether every day strictly between [lastLogin] and [today] is covered by a
 * streak pause, so the streak survives e.g. maintenance downtimes. `false` if [today] is not
 * after [lastLogin] or there are no pauses.
 */
fun isGapBridgedByPauses(
    pauses: List<PlaytimeStreakPause>,
    lastLogin: LocalDate,
    today: LocalDate
): Boolean = isGapBridged(pauses.map { it.startDate..it.endDate }, lastLogin, today)

/** [isGapBridgedByPauses] for pauses given as date ranges. */
fun isGapBridged(
    pauses: List<ClosedRange<LocalDate>>,
    lastLogin: LocalDate,
    today: LocalDate
): Boolean {
    if (pauses.isEmpty() || !today.isAfter(lastLogin)) {
        return false
    }

    var day = lastLogin.plusDays(1)
    while (day.isBefore(today)) {
        if (pauses.none { day in it }) {
            return false
        }
        day = day.plusDays(1)
    }

    return true
}
