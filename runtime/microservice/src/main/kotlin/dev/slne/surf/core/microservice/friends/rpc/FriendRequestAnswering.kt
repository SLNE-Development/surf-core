package dev.slne.surf.core.microservice.friends.rpc

import dev.slne.surf.core.api.friends.model.Friendship
import dev.slne.surf.core.core.common.friends.rpc.FriendRequestAnswer
import dev.slne.surf.core.core.common.friends.rpc.FriendRequestState

/**
 * What answering a friend request does, in this order. The caller runs it in one transaction, so
 * the deletion of the request decides: only the answer that deleted it goes on, a second answer or
 * one racing a withdrawal gets [FriendRequestAnswer.NotFound] and changes nothing.
 */
object FriendRequestAnswering {
    suspend fun answer(
        state: FriendRequestState,
        deleteRequest: suspend () -> Boolean,
        deleteCounterRequest: suspend () -> Unit,
        createFriendship: suspend () -> List<Friendship>,
        recordDeclineCooldown: suspend () -> Unit,
    ): FriendRequestAnswer {
        if (!deleteRequest()) return FriendRequestAnswer.NotFound

        return when (state) {
            FriendRequestState.ACCEPT -> {
                // Both had asked each other: the other request is answered by the friendship too.
                deleteCounterRequest()
                FriendRequestAnswer.Accepted(createFriendship())
            }

            FriendRequestState.DECLINE -> {
                recordDeclineCooldown()
                FriendRequestAnswer.Declined
            }
        }
    }
}
