package dev.slne.surf.core.api.playtime.session

import dev.slne.surf.api.core.serializer.java.datetime.date.local.SerializableLocalDate
import java.time.LocalDate
import kotlinx.serialization.Serializable

@Serializable
data class PlaytimeStreakPause(
    val id: Long,
    val startDate: SerializableLocalDate,
    val endDate: SerializableLocalDate
) {
    operator fun contains(date: LocalDate) =
        !date.isBefore(startDate) && !date.isAfter(endDate)
}
