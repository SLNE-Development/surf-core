package dev.slne.surf.core.core.common.friends.rpc

import kotlinx.serialization.Serializable

/**
 * How a friend request is answered.
 */
@Serializable
enum class FriendRequestState {
    ACCEPT,
    DECLINE
}
