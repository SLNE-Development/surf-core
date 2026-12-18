package dev.slne.surf.core.microservice.chat.rpc

import dev.slne.surf.core.api.chat.entry.IgnoreListEntry
import dev.slne.surf.core.core.common.chat.rpc.ChatIgnoreRpcService
import dev.slne.surf.core.microservice.chat.repository.ignore.IgnoreRepository
import dev.slne.surf.core.microservice.friends.db.repository.FriendRequestRepository
import dev.slne.surf.core.microservice.player.repository.SurfPlayerRepository
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import java.util.*

object ChatIgnoreRpcServiceImpl : ChatIgnoreRpcService {
    override suspend fun createIgnore(playerUuid: UUID, targetUuid: UUID): Boolean = suspendTransaction {
        IgnoreCreation.create(
            targetHasJoined = { SurfPlayerRepository.exists(targetUuid) },
            storeIgnore = { IgnoreRepository.ignore(playerUuid, targetUuid) },
            deleteFriendRequests = { FriendRequestRepository.deleteFriendRequestsBetween(playerUuid, targetUuid) },
        )
    }

    override suspend fun deleteIgnore(playerUuid: UUID, targetUuid: UUID): Boolean =
        IgnoreRepository.unignore(playerUuid, targetUuid)

    override suspend fun isIgnoring(playerUuid: UUID, targetUuid: UUID): Boolean =
        IgnoreRepository.isIgnoring(playerUuid, targetUuid)

    override suspend fun findIgnoreList(playerUuid: UUID): List<IgnoreListEntry> =
        IgnoreRepository.findAllByUuid(playerUuid)
}
