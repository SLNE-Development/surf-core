package dev.slne.surf.core.core.common.friends.rpc

import dev.slne.surf.core.api.friends.model.Friendship
import kotlinx.serialization.Serializable

/**
 * What the microservice did when a friend request was answered.
 */
@Serializable
sealed interface FriendRequestAnswer {
    /**
     * The friendship was created; [friendships] are both stored directions, with the timestamp the
     * microservice stored, so clients add exactly what the database holds.
     */
    @Serializable
    data class Accepted(val friendships: List<Friendship>) : FriendRequestAnswer

    /** The request was declined. */
    @Serializable
    data object Declined : FriendRequestAnswer

    /**
     * There was no such request (already answered, withdrawn, or never stored): nothing changed.
     * The microservice decides this atomically, so a withdrawal racing an acceptance never ends in
     * a friendship.
     */
    @Serializable
    data object NotFound : FriendRequestAnswer
}
