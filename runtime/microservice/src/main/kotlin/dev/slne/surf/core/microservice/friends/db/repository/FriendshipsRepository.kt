package dev.slne.surf.core.microservice.friends.db.repository

import dev.slne.surf.core.api.friends.model.Friendship
import dev.slne.surf.core.microservice.friends.db.table.FriendshipsTable
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.and
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.eq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.or
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.deleteWhere
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.insertIgnore
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.select
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.selectAll
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import java.time.OffsetDateTime
import java.util.*
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.singleOrNull
import kotlinx.coroutines.flow.toList

object FriendshipsRepository {
    suspend fun fetchFriendships() = suspendTransaction {
        FriendshipsTable.selectAll()
            .map {
                Friendship(
                    playerUuid = it[FriendshipsTable.playerUuid],
                    friendUuid = it[FriendshipsTable.friendUuid],
                    createdAt = it[FriendshipsTable.createdAt],
                )
            }
            .toList()
    }

    /**
     * Stores the friendship between [playerA] and [playerB] in both directions and returns both rows
     * as read back from the database, so callers see the timestamp exactly as it was stored. A
     * direction that already exists is kept (ON CONFLICT DO NOTHING), so this never fails on the
     * unique index.
     */
    suspend fun createFriendship(
        playerA: UUID,
        playerB: UUID,
        createdAt: OffsetDateTime
    ): List<Friendship> = suspendTransaction {
        FriendshipsTable.insertIgnore {
            it[playerUuid] = playerA
            it[friendUuid] = playerB
            it[this.createdAt] = createdAt
        }

        FriendshipsTable.insertIgnore {
            it[playerUuid] = playerB
            it[friendUuid] = playerA
            it[this.createdAt] = createdAt
        }

        FriendshipsTable.selectAll()
            .where {
                ((FriendshipsTable.playerUuid eq playerA) and (FriendshipsTable.friendUuid eq playerB)) or
                        ((FriendshipsTable.playerUuid eq playerB) and (FriendshipsTable.friendUuid eq playerA))
            }
            .map {
                Friendship(
                    playerUuid = it[FriendshipsTable.playerUuid],
                    friendUuid = it[FriendshipsTable.friendUuid],
                    createdAt = it[FriendshipsTable.createdAt],
                )
            }
            .toList()
    }

    /** Whether [playerA] is friends with [playerB]. */
    suspend fun existsFriendship(playerA: UUID, playerB: UUID): Boolean = suspendTransaction {
        FriendshipsTable
            .select(FriendshipsTable.id)
            .where { (FriendshipsTable.playerUuid eq playerA) and (FriendshipsTable.friendUuid eq playerB) }
            .limit(1)
            .singleOrNull() != null
    }

    /** Deletes the friendship between [playerA] and [playerB] in both directions; `false` if there was none. */
    suspend fun deleteFriendship(
        playerA: UUID,
        playerB: UUID
    ): Boolean = suspendTransaction {
        FriendshipsTable.deleteWhere {
            ((FriendshipsTable.playerUuid eq playerA) and
                    (FriendshipsTable.friendUuid eq playerB)) or
                    ((FriendshipsTable.playerUuid eq playerB) and
                            (FriendshipsTable.friendUuid eq playerA))
        } > 0
    }
}