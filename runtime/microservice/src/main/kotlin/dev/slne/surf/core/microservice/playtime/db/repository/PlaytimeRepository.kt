package dev.slne.surf.core.microservice.playtime.db.repository

import dev.slne.surf.api.core.util.freeze
import dev.slne.surf.api.core.util.mutableObjectSetOf
import dev.slne.surf.core.api.playtime.session.PlaytimeFilter
import dev.slne.surf.core.api.playtime.session.PlaytimeSession
import dev.slne.surf.core.microservice.playtime.db.table.DurationSecondsExpression
import dev.slne.surf.core.microservice.playtime.db.table.PlaytimeSessionsTable
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.Op
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.ResultRow
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.and
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.eq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.greater
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.inList
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.less
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.neq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.sum
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.javatime.CustomDateTimeFunction
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.javatime.dateTimeParam
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.select
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.selectAll
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.upsert
import it.unimi.dsi.fastutil.objects.Object2LongMap
import it.unimi.dsi.fastutil.objects.Object2LongMaps
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap
import it.unimi.dsi.fastutil.objects.ObjectSet
import java.time.temporal.ChronoUnit
import java.util.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toCollection

object PlaytimeRepository {
    suspend fun saveSession(session: PlaytimeSession): Boolean = saveSessions(listOf(session)) == 1

    /**
     * Stores [sessions] in one transaction, replacing earlier saves of the same sessions. Sessions
     * shorter than one minute are skipped; returns how many were stored.
     */
    suspend fun saveSessions(sessions: Collection<PlaytimeSession>): Int {
        val storable = sessions.filter { it.startTime.until(it.endTime, ChronoUnit.MINUTES) >= 1 }
        if (storable.isEmpty()) return 0

        suspendTransaction {
            for (session in storable) {
                PlaytimeSessionsTable.upsert(PlaytimeSessionsTable.sessionUuid) {
                    it[sessionUuid] = session.sessionId
                    it[this.playerUuid] = session.playerUuid
                    it[serverName] = session.server
                    it[serverId] = session.server
                    it[serverCategory] = session.category
                    it[startTime] = session.startTime
                    it[endTime] = session.endTime
                }
            }
        }

        return storable.size
    }

    suspend fun loadSessions(playerUuid: UUID): ObjectSet<PlaytimeSession> = suspendTransaction {
        PlaytimeSessionsTable.selectAll().where(PlaytimeSessionsTable.playerUuid eq playerUuid)
            .map { row -> row.toPlaytimeSession(playerUuid) }
            .collectToSessions()
    }

    /**
     * The summed duration in whole seconds of the sessions of [playerUuid], restricted to
     * [serverName] and [category] where given and without the session [excludedSessionId]. Each
     * session counts its whole seconds, like [PlaytimeSession.durationSeconds].
     */
    suspend fun sumPlaytimeSeconds(
        playerUuid: UUID,
        serverName: String?,
        category: String?,
        excludedSessionId: UUID?
    ): Long = suspendTransaction {
        val durationSeconds = DurationSecondsExpression(
            start = PlaytimeSessionsTable.startTime,
            end = PlaytimeSessionsTable.endTime
        )
        val totalSeconds = durationSeconds.sum()

        var condition: Op<Boolean> = PlaytimeSessionsTable.playerUuid eq playerUuid
        serverName?.let { condition = condition and (PlaytimeSessionsTable.serverName eq it) }
        category?.let { condition = condition and (PlaytimeSessionsTable.serverCategory eq it) }
        excludedSessionId?.let { condition = condition and (PlaytimeSessionsTable.sessionUuid neq it) }

        PlaytimeSessionsTable
            .select(totalSeconds)
            .where(condition)
            .firstOrNull()
            ?.get(totalSeconds)
            ?: 0L
    }

    /**
     * Sums the stored playtime per player of all sessions matching [filter], counting only the
     * whole seconds of each session inside the window of [filter]. The database clips and sums
     * the sessions, so only one row per player is transferred.
     */
    suspend fun loadPlaytimePerPlayer(filter: PlaytimeFilter): Object2LongMap<UUID> {
        if (filter.matchesNothing()) {
            return Object2LongMaps.emptyMap()
        }

        val totalSeconds = DurationSecondsExpression(
            start = CustomDateTimeFunction(
                "GREATEST",
                PlaytimeSessionsTable.startTime,
                dateTimeParam(filter.from)
            ),
            end = CustomDateTimeFunction(
                "LEAST",
                PlaytimeSessionsTable.endTime,
                dateTimeParam(filter.to)
            )
        ).sum()

        return suspendTransaction {
            val playtime = Object2LongOpenHashMap<UUID>()

            PlaytimeSessionsTable
                .select(PlaytimeSessionsTable.playerUuid, totalSeconds)
                .where(filter.toCondition())
                .groupBy(PlaytimeSessionsTable.playerUuid)
                .collect { row ->
                    val seconds = row[totalSeconds] ?: 0

                    if (seconds > 0) {
                        playtime.put(row[PlaytimeSessionsTable.playerUuid], seconds)
                    }
                }

            Object2LongMaps.unmodifiable(playtime)
        }
    }

    private fun PlaytimeFilter.toCondition(): Op<Boolean> {
        var condition: Op<Boolean> =
            (PlaytimeSessionsTable.startTime less to) and (PlaytimeSessionsTable.endTime greater from)

        servers?.let { condition = condition and (PlaytimeSessionsTable.serverName inList it) }
        categories?.let { condition = condition and (PlaytimeSessionsTable.serverCategory inList it) }
        players?.let { condition = condition and (PlaytimeSessionsTable.playerUuid inList it) }

        return condition
    }

    private fun ResultRow.toPlaytimeSession(playerUuid: UUID) = PlaytimeSession(
        sessionId = this[PlaytimeSessionsTable.sessionUuid],
        playerUuid = playerUuid,
        server = this[PlaytimeSessionsTable.serverName],
        category = this[PlaytimeSessionsTable.serverCategory],
        startTime = this[PlaytimeSessionsTable.startTime],
        endTime = this[PlaytimeSessionsTable.endTime],
    )

    private suspend fun Flow<PlaytimeSession>.collectToSessions(): ObjectSet<PlaytimeSession> =
        toCollection(mutableObjectSetOf()).freeze()
}
