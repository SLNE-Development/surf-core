package dev.slne.surf.core.microservice.friends.db.repository

import dev.slne.surf.core.api.friends.model.FriendRequest
import dev.slne.surf.core.microservice.friends.db.table.FriendRequestsTable
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.Op
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.and
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.eq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.or
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.deleteWhere
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.insertIgnore
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.select
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.selectAll
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import java.util.*
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.singleOrNull
import kotlinx.coroutines.flow.toList

object FriendRequestRepository {
    suspend fun fetchFriendRequests(): List<FriendRequest> = suspendTransaction {
        FriendRequestsTable.selectAll().map {
            FriendRequest(
                senderUuid = it[FriendRequestsTable.senderUuid],
                targetUuid = it[FriendRequestsTable.targetUuid],
                createdAt = it[FriendRequestsTable.createdAt]
            )
        }.toList()
    }

    /**
     * Stores [friendRequest]; `false` if the unique index on (sender, target) already had one. Uses
     * ON CONFLICT DO NOTHING rather than catching the violation: PostgreSQL aborts the whole
     * transaction on a failed statement.
     */
    suspend fun createFriendRequest(
        friendRequest: FriendRequest
    ): Boolean = suspendTransaction {
        FriendRequestsTable.insertIgnore {
            it[this.senderUuid] = friendRequest.senderUuid
            it[this.targetUuid] = friendRequest.targetUuid
            it[this.createdAt] = friendRequest.createdAt
        }.insertedCount > 0
    }

    /** Whether the request from [senderUuid] to [targetUuid] is pending. */
    suspend fun existsFriendRequest(senderUuid: UUID, targetUuid: UUID): Boolean = suspendTransaction {
        FriendRequestsTable
            .select(FriendRequestsTable.id)
            .where { isRequest(senderUuid, targetUuid) }
            .limit(1)
            .singleOrNull() != null
    }

    /** @return whether there was a request from [senderUuid] to [targetUuid] */
    suspend fun deleteFriendRequest(
        senderUuid: UUID,
        targetUuid: UUID
    ): Boolean = suspendTransaction {
        FriendRequestsTable.deleteWhere { isRequest(senderUuid, targetUuid) } > 0
    }

    /** Deletes the requests between [playerA] and [playerB] in both directions. */
    suspend fun deleteFriendRequestsBetween(
        playerA: UUID,
        playerB: UUID
    ) = suspendTransaction {
        FriendRequestsTable.deleteWhere { isRequest(playerA, playerB) or isRequest(playerB, playerA) }

        Unit
    }

    private fun isRequest(senderUuid: UUID, targetUuid: UUID): Op<Boolean> =
        (FriendRequestsTable.senderUuid eq senderUuid) and (FriendRequestsTable.targetUuid eq targetUuid)
}
