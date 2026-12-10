package dev.slne.surf.core.microservice.playtime.db.repository

import dev.slne.surf.core.core.common.playtime.payout.PlaytimePayoutKind
import dev.slne.surf.core.microservice.playtime.db.table.PlaytimePayoutsTable
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.and
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.eq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.inList
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.less
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.insertIgnore
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.select
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.update
import java.util.*
import kotlinx.coroutines.flow.collect

/**
 * The paid-out playtime marks, see [dev.slne.surf.core.core.common.playtime.payout.PlaytimePayouts].
 */
object PlaytimePayoutRepository {
    suspend fun createMissingMarks(
        playerUuid: UUID,
        server: String,
        initialMarks: Map<PlaytimePayoutKind, Long>
    ): Map<PlaytimePayoutKind, Long> {
        if (initialMarks.isEmpty()) return emptyMap()

        return suspendTransaction {
            for ((kind, mark) in initialMarks) {
                // insertIgnore: an existing mark is never replaced by the caller's initial one.
                PlaytimePayoutsTable.insertIgnore {
                    it[this.playerUuid] = playerUuid
                    it[serverName] = server
                    it[serverId] = server
                    it[this.kind] = kind
                    it[paidSeconds] = mark
                }
            }

            val marks = EnumMap<PlaytimePayoutKind, Long>(PlaytimePayoutKind::class.java)
            PlaytimePayoutsTable
                .select(PlaytimePayoutsTable.kind, PlaytimePayoutsTable.paidSeconds)
                .where(
                    (PlaytimePayoutsTable.playerUuid eq playerUuid) and
                            (PlaytimePayoutsTable.serverName eq server) and
                            (PlaytimePayoutsTable.kind inList initialMarks.keys)
                )
                .collect { row -> marks[row[PlaytimePayoutsTable.kind]] = row[PlaytimePayoutsTable.paidSeconds] }
            marks
        }
    }

    /**
     * Moves the mark to [boundarySeconds] if it is below, in one conditional `UPDATE`; returns
     * whether it moved. Two concurrent claims of the same boundary cannot both succeed.
     */
    suspend fun claim(
        playerUuid: UUID,
        server: String,
        kind: PlaytimePayoutKind,
        boundarySeconds: Long
    ): Boolean = suspendTransaction {
        PlaytimePayoutsTable.update({
            (PlaytimePayoutsTable.playerUuid eq playerUuid) and
                    (PlaytimePayoutsTable.serverName eq server) and
                    (PlaytimePayoutsTable.kind eq kind) and
                    (PlaytimePayoutsTable.paidSeconds less boundarySeconds)
        }) {
            it[paidSeconds] = boundarySeconds
        } == 1
    }
}
