package dev.slne.surf.core.core.common.friends.rpc

import dev.slne.surf.core.api.friends.model.FriendRequest
import dev.slne.surf.core.api.friends.model.Friendship
import dev.slne.surf.core.api.friends.result.FriendRequestCreateResult
import dev.slne.surf.core.api.friends.result.FriendRequestRemoveResult
import dev.slne.surf.core.api.friends.result.FriendshipRemoveResult
import dev.slne.surf.rabbitmq.api.rpc.RpcService
import java.util.*

/**
 * Friend requests and friendships stored by the microservice.
 *
 * The clients check the preconditions (already friends, request already sent, ...) against their
 * synchronized state before calling, to answer without a round trip. The microservice checks them
 * again against the database, which is the only place two servers acting at once cannot both pass,
 * and answers every expected failure with a sealed result instead of an exception.
 */
@RpcService
interface FriendsRpcService {
    /** Every pending friend request. */
    suspend fun findAllFriendRequests(): List<FriendRequest>

    /**
     * Stores a request from [senderUuid] to [targetUuid], unless both are already friends
     * ([FriendRequestCreateResult.AlreadyFriends]), [targetUuid] already sent [senderUuid] one
     * ([FriendRequestCreateResult.AlreadyReceivedFriendRequest]), [targetUuid] never joined the
     * network or one of both ignores the other ([FriendRequestCreateResult.Blocked]),
     * [targetUuid] turned off the setting `friend:requests`
     * ([FriendRequestCreateResult.RequestsDisabled]), [senderUuid] is on cooldown for [targetUuid]
     * ([FriendRequestCreateResult.OnCooldown]) or the request is already pending
     * ([FriendRequestCreateResult.AlreadySentFriendRequest]), checked in this order. [privileges]
     * lift the ignore of [targetUuid] and the cooldown. [senderUuid] and [targetUuid] must differ.
     */
    suspend fun createFriendRequest(
        senderUuid: UUID,
        targetUuid: UUID,
        privileges: FriendRequestPrivileges
    ): FriendRequestCreateResult

    /**
     * Deletes the friend request cooldowns of [senderUuid], only the one towards [targetUuid] if
     * given; returns how many were deleted.
     */
    suspend fun deleteFriendRequestCooldowns(senderUuid: UUID, targetUuid: UUID?): Int

    /**
     * Removes the request from [senderUuid] to [targetUuid] and puts [senderUuid] on the withdraw
     * cooldown; [FriendRequestRemoveResult.NotSentFriendRequest] if there was none.
     */
    suspend fun revokeFriendRequest(senderUuid: UUID, targetUuid: UUID): FriendRequestRemoveResult

    /**
     * Removes the request from [senderUuid] to [targetUuid], in one transaction with the rest:
     * [FriendRequestState.ACCEPT] also removes a request in the other direction and creates the
     * friendship, returning both stored directions ([FriendRequestAnswer.Accepted]);
     * [FriendRequestState.DECLINE] puts [senderUuid] on the decline cooldown. Without a pending
     * request nothing happens ([FriendRequestAnswer.NotFound]).
     */
    suspend fun answerFriendRequest(
        senderUuid: UUID,
        targetUuid: UUID,
        state: FriendRequestState
    ): FriendRequestAnswer

    /** Every friendship, stored once per direction. */
    suspend fun findAllFriendships(): List<Friendship>

    /**
     * Removes the friendship between [senderUuid] and [targetUuid] in both directions;
     * [FriendshipRemoveResult.NotFriends] if there was none.
     */
    suspend fun deleteFriendship(senderUuid: UUID, targetUuid: UUID): FriendshipRemoveResult
}
