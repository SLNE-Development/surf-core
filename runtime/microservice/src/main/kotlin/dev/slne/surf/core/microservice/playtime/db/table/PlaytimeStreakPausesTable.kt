package dev.slne.surf.core.microservice.playtime.db.table

import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.dao.id.LongIdTable
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.javatime.date

object PlaytimeStreakPausesTable : LongIdTable("${CoreSchemas.playtime}.playtime_streak_pauses") {
    val startDate = date("start_date")
    val endDate = date("end_date")
}
