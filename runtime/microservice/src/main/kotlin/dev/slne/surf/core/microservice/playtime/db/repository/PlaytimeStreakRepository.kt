package dev.slne.surf.core.microservice.playtime.db.repository

import dev.slne.surf.api.core.util.mutableObject2IntMapOf
import dev.slne.surf.api.core.util.mutableObject2ObjectMapOf
import dev.slne.surf.api.core.util.mutableObjectSetOf
import dev.slne.surf.core.api.playtime.session.PlaytimeStreak
import dev.slne.surf.core.core.common.playtime.rpc.LoginStreakUpdate
import dev.slne.surf.core.microservice.playtime.db.table.PlaytimeSessionsTable
import dev.slne.surf.core.microservice.playtime.db.table.PlaytimeStreakPausesTable
import dev.slne.surf.core.microservice.playtime.db.table.PlaytimeStreaksTable
import dev.slne.surf.core.microservice.playtime.streak.LoginStreaks
import dev.slne.surf.core.microservice.playtime.streak.PlaytimeClock
import dev.slne.surf.core.microservice.playtime.streak.StreakState
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.eq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.select
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.selectAll
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.upsert
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet
import java.time.LocalDate
import java.util.*
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toCollection
import kotlinx.coroutines.flow.toList

object PlaytimeStreakRepository {
    suspend fun findStreakInformation(playerUuid: UUID) = suspendTransaction {
        PlaytimeStreaksTable.selectAll().where(PlaytimeStreaksTable.playerUuid eq playerUuid)
            .map { row ->
                PlaytimeStreak(
                    playerUuid = playerUuid,
                    currentLoginStreak = row[PlaytimeStreaksTable.currentLoginStreak],
                    longestLoginStreak = row[PlaytimeStreaksTable.highestLoginStreak],
                    lastLoginDate = row[PlaytimeStreaksTable.lastLoginDate]
                )
            }.firstOrNull()
    }


    suspend fun saveStreak(playerUuid: UUID, streak: Int, date: LocalDate) = suspendTransaction {
        val currentHighest = loadHighestStreak(playerUuid)
        val newHighest = maxOf(currentHighest, streak)

        PlaytimeStreaksTable.upsert(PlaytimeStreaksTable.playerUuid) {
            it[this.playerUuid] = playerUuid
            it[currentLoginStreak] = streak
            it[highestLoginStreak] = newHighest
            it[lastLoginDate] = date
        }
    }

    /**
     * Advances the stored streak of [playerUuid] for a login today ([PlaytimeClock]), following
     * [LoginStreaks.advance]; a player without a stored streak gets one calculated from their
     * sessions ([LoginStreaks.firstLogin]).
     */
    suspend fun updateLoginStreak(playerUuid: UUID): LoginStreakUpdate = suspendTransaction {
        updateLoginStreak(playerUuid, PlaytimeClock.today(), loadPauseRanges())
    }

    /**
     * [updateLoginStreak] for several players in one transaction, for players who stay online
     * across midnight. Players whose streak already counts today are only read.
     */
    suspend fun updateLoginStreaks(playerUuids: Set<UUID>): Map<UUID, LoginStreakUpdate> {
        if (playerUuids.isEmpty()) return emptyMap()

        return suspendTransaction {
            val today = PlaytimeClock.today()
            val pauses = loadPauseRanges()

            playerUuids.associateWith { updateLoginStreak(it, today, pauses) }
        }
    }

    private suspend fun updateLoginStreak(
        playerUuid: UUID,
        today: LocalDate,
        pauses: List<ClosedRange<LocalDate>>
    ): LoginStreakUpdate {
        val stored = findStreakInformation(playerUuid)

        if (stored == null) {
            val created = LoginStreaks.firstLogin(loadLoginDates(playerUuid), pauses, today)
            saveStreak(playerUuid, created.current, checkNotNull(created.lastLogin))

            return LoginStreakUpdate.Created(
                PlaytimeStreak(playerUuid, created.current, created.current, created.lastLogin)
            )
        }

        val before = StreakState(stored.currentLoginStreak, stored.lastLoginDate)
        val after = LoginStreaks.advance(before, today, pauses)

        if (after != before) {
            saveStreak(playerUuid, after.current, checkNotNull(after.lastLogin))
        }

        return LoginStreakUpdate.Updated(
            PlaytimeStreak(playerUuid, after.current, maxOf(stored.longestLoginStreak, after.current), after.lastLogin)
        )
    }

    /**
     * The current login streak of [playerUuid] as of today ([PlaytimeClock]), without storing
     * anything: the stored streak while it is still running, otherwise `0`; for a player without a
     * stored streak the one calculated from their sessions up to their last login day, if it is
     * still running.
     */
    suspend fun calculateStreak(playerUuid: UUID) = suspendTransaction {
        val today = PlaytimeClock.today()
        val pauses = loadPauseRanges()
        val stored = findStreakInformation(playerUuid)

        val state = if (stored != null) {
            StreakState(stored.currentLoginStreak, stored.lastLoginDate)
        } else {
            val loginDates = loadLoginDates(playerUuid).filterTo(mutableObjectSetOf()) { !it.isAfter(today) }
            val lastLogin = loginDates.maxOrNull() ?: return@suspendTransaction 0
            StreakState(LoginStreaks.count(loginDates, pauses, lastLogin), lastLogin)
        }

        LoginStreaks.currentOn(state, today, pauses)
    }

    /**
     * Recalculates the streak from the stored sessions (pause-aware) as of the player's
     * last login date and persists the result. Returns null if the player has no sessions.
     */
    suspend fun recalculateStreak(playerUuid: UUID) = suspendTransaction {
        val loginDates = loadLoginDates(playerUuid)

        if (loginDates.isEmpty()) {
            return@suspendTransaction null
        }

        val lastLogin = loginDates.max()
        val streak = LoginStreaks.count(loginDates, loadPauseRanges(), lastLogin)

        val newHighest = maxOf(loadHighestStreak(playerUuid), streak)

        PlaytimeStreaksTable.upsert(PlaytimeStreaksTable.playerUuid) {
            it[this.playerUuid] = playerUuid
            it[currentLoginStreak] = streak
            it[highestLoginStreak] = newHighest
            it[lastLoginDate] = lastLogin
        }

        PlaytimeStreak(playerUuid, streak, newHighest, lastLogin)
    }

    suspend fun recalculateAllStreaks() = suspendTransaction {
        val loginDatesByPlayer = mutableObject2ObjectMapOf<UUID, ObjectOpenHashSet<LocalDate>>()

        PlaytimeSessionsTable
            .select(PlaytimeSessionsTable.playerUuid, PlaytimeSessionsTable.startTime)
            .collect { row ->
                loginDatesByPlayer
                    .getOrPut(row[PlaytimeSessionsTable.playerUuid]) { ObjectOpenHashSet() }
                    .add(row[PlaytimeSessionsTable.startTime].toLocalDate())
            }

        if (loginDatesByPlayer.isEmpty()) {
            return@suspendTransaction 0
        }

        val pauses = loadPauseRanges()

        val highestByPlayer = mutableObject2IntMapOf<UUID>().apply { defaultReturnValue(0) }

        PlaytimeStreaksTable
            .select(PlaytimeStreaksTable.playerUuid, PlaytimeStreaksTable.highestLoginStreak)
            .collect { row ->
                highestByPlayer.put(
                    row[PlaytimeStreaksTable.playerUuid],
                    row[PlaytimeStreaksTable.highestLoginStreak]
                )
            }

        for ((uuid, loginDates) in loginDatesByPlayer) {
            val lastLogin = loginDates.max()
            val streak = LoginStreaks.count(loginDates, pauses, lastLogin)
            val newHighest = maxOf(highestByPlayer.getInt(uuid), streak)

            PlaytimeStreaksTable.upsert(PlaytimeStreaksTable.playerUuid) {
                it[this.playerUuid] = uuid
                it[currentLoginStreak] = streak
                it[highestLoginStreak] = newHighest
                it[lastLoginDate] = lastLogin
            }
        }

        loginDatesByPlayer.size
    }

    private suspend fun loadHighestStreak(playerUuid: UUID) = PlaytimeStreaksTable
        .select(PlaytimeStreaksTable.highestLoginStreak)
        .where { PlaytimeStreaksTable.playerUuid eq playerUuid }
        .firstOrNull()
        ?.get(PlaytimeStreaksTable.highestLoginStreak)
        ?: 0

    private suspend fun loadLoginDates(playerUuid: UUID): Set<LocalDate> = PlaytimeSessionsTable
        .select(PlaytimeSessionsTable.startTime)
        .where { PlaytimeSessionsTable.playerUuid eq playerUuid }
        .map { it[PlaytimeSessionsTable.startTime].toLocalDate() }
        .toCollection(mutableObjectSetOf())

    private suspend fun loadPauseRanges(): List<ClosedRange<LocalDate>> = PlaytimeStreakPausesTable.selectAll()
        .map { it[PlaytimeStreakPausesTable.startDate]..it[PlaytimeStreakPausesTable.endDate] }
        .toList()
}
