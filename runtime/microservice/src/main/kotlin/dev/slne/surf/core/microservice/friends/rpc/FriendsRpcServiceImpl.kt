package dev.slne.surf.core.microservice.friends.rpc

import dev.slne.surf.core.api.friends.model.FriendRequest
import dev.slne.surf.core.api.friends.model.Friendship
import dev.slne.surf.core.api.friends.result.FriendRequestCreateResult
import dev.slne.surf.core.api.friends.result.FriendRequestRemoveResult
import dev.slne.surf.core.api.friends.result.FriendshipRemoveResult
import dev.slne.surf.core.api.settings.setting.SettingKeys
import dev.slne.surf.core.core.common.friends.rpc.FriendRequestAnswer
import dev.slne.surf.core.core.common.friends.rpc.FriendRequestPrivileges
import dev.slne.surf.core.core.common.friends.rpc.FriendRequestState
import dev.slne.surf.core.core.common.friends.rpc.FriendsRpcService
import dev.slne.surf.core.microservice.chat.repository.ignore.IgnoreRepository
import dev.slne.surf.core.microservice.friends.cooldown.FriendRequestCooldownKind
import dev.slne.surf.core.microservice.friends.cooldown.FriendRequestCooldowns
import dev.slne.surf.core.microservice.friends.db.repository.FriendRequestCooldownRepository
import dev.slne.surf.core.microservice.friends.db.repository.FriendRequestRepository
import dev.slne.surf.core.microservice.friends.db.repository.FriendshipsRepository
import dev.slne.surf.core.microservice.player.repository.SurfPlayerRepository
import dev.slne.surf.core.microservice.settings.repository.PlayerSettingsRepository
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import java.time.OffsetDateTime
import java.util.*

object FriendsRpcServiceImpl : FriendsRpcService {
    override suspend fun findAllFriendRequests(): List<FriendRequest> =
        FriendRequestRepository.fetchFriendRequests()

    override suspend fun createFriendRequest(
        senderUuid: UUID,
        targetUuid: UUID,
        privileges: FriendRequestPrivileges
    ): FriendRequestCreateResult = suspendTransaction {
        require(senderUuid != targetUuid) { "A player cannot send themselves a friend request" }

        FriendRequestGate.conflict(
            targetUuid,
            alreadyFriends = { FriendshipsRepository.existsFriendship(senderUuid, targetUuid) },
            targetAlreadySentRequest = { FriendRequestRepository.existsFriendRequest(targetUuid, senderUuid) },
        )?.let { return@suspendTransaction it }

        FriendRequestGate.refusal(
            targetUuid,
            privileges,
            targetHasJoined = { SurfPlayerRepository.exists(targetUuid) },
            senderIgnoresTarget = { IgnoreRepository.isIgnoring(senderUuid, targetUuid) },
            targetIgnoresSender = { IgnoreRepository.isIgnoring(targetUuid, senderUuid) },
            targetAcceptsRequests = { acceptsFriendRequests(targetUuid) },
            remainingCooldown = { FriendRequestCooldowns.remaining(senderUuid, targetUuid) },
        )?.let { return@suspendTransaction it }

        val friendRequest = FriendRequest(
            senderUuid = senderUuid,
            targetUuid = targetUuid,
            createdAt = OffsetDateTime.now(),
        )

        if (!FriendRequestRepository.createFriendRequest(friendRequest)) {
            return@suspendTransaction FriendRequestCreateResult.AlreadySentFriendRequest(targetUuid)
        }

        FriendRequestCreateResult.Success(friendRequest)
    }

    override suspend fun deleteFriendRequestCooldowns(senderUuid: UUID, targetUuid: UUID?): Int =
        FriendRequestCooldownRepository.deleteCooldowns(senderUuid, targetUuid)

    override suspend fun revokeFriendRequest(
        senderUuid: UUID,
        targetUuid: UUID
    ): FriendRequestRemoveResult = suspendTransaction {
        if (!FriendRequestRepository.deleteFriendRequest(senderUuid, targetUuid)) {
            return@suspendTransaction FriendRequestRemoveResult.NotSentFriendRequest(targetUuid)
        }

        FriendRequestCooldowns.record(senderUuid, targetUuid, FriendRequestCooldownKind.WITHDRAW)
        FriendRequestRemoveResult.Success
    }

    override suspend fun answerFriendRequest(
        senderUuid: UUID,
        targetUuid: UUID,
        state: FriendRequestState
    ): FriendRequestAnswer = suspendTransaction {
        FriendRequestAnswering.answer(
            state,
            deleteRequest = { FriendRequestRepository.deleteFriendRequest(senderUuid, targetUuid) },
            deleteCounterRequest = { FriendRequestRepository.deleteFriendRequest(targetUuid, senderUuid) },
            createFriendship = {
                FriendshipsRepository.createFriendship(senderUuid, targetUuid, OffsetDateTime.now())
            },
            recordDeclineCooldown = {
                FriendRequestCooldowns.record(senderUuid, targetUuid, FriendRequestCooldownKind.DECLINE)
            },
        )
    }

    /** Whether [targetUuid] accepts friend requests (setting [SettingKeys.FRIEND_REQUESTS]). */
    private suspend fun acceptsFriendRequests(targetUuid: UUID): Boolean {
        val key = SettingKeys.FRIEND_REQUESTS
        val value = PlayerSettingsRepository.findSettingValueOrDefault(targetUuid, key.name)
            ?: return key.defaultValue

        return runCatching { key.deserialize(value) }.getOrDefault(key.defaultValue)
    }

    override suspend fun findAllFriendships(): List<Friendship> =
        FriendshipsRepository.fetchFriendships()

    override suspend fun deleteFriendship(senderUuid: UUID, targetUuid: UUID): FriendshipRemoveResult =
        if (FriendshipsRepository.deleteFriendship(senderUuid, targetUuid)) {
            FriendshipRemoveResult.Success
        } else {
            FriendshipRemoveResult.NotFriends(targetUuid)
        }
}
