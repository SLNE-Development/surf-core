package dev.slne.surf.core.api.friends

import dev.slne.surf.core.api.feature.requiredFeatureService
import dev.slne.surf.core.api.friends.model.FriendRequest
import dev.slne.surf.core.api.friends.model.Friendship
import dev.slne.surf.core.api.friends.result.FriendRequestCreateResult
import dev.slne.surf.core.api.friends.result.FriendRequestRemoveResult
import dev.slne.surf.core.api.friends.result.FriendRequestStateResult
import dev.slne.surf.core.api.friends.result.FriendshipRemoveResult
import it.unimi.dsi.fastutil.objects.ObjectSet
import java.util.*
import org.jetbrains.annotations.UnmodifiableView

private val instance = requiredFeatureService<SurfFriendsApi>("friends")

/**
 * Entry point to friendships and friend requests.
 *
 * Non-suspending members answer from the friendships and requests synchronized to this server.
 * Everything about a single player is also available through [FriendsCapability].
 */
public interface SurfFriendsApi {

    /** The pending friend requests the player identified by [uuid] received. */
    public fun receivedFriendRequests(uuid: UUID): @UnmodifiableView ObjectSet<FriendRequest>

    /** The pending friend requests the player identified by [uuid] sent. */
    public fun sentFriendRequests(uuid: UUID): @UnmodifiableView ObjectSet<FriendRequest>

    /** The friendships of the player identified by [uuid], seen from their side. */
    public fun friendships(uuid: UUID): @UnmodifiableView ObjectSet<Friendship>

    /** The friends of the player identified by [uuid] that are online anywhere in the network. */
    public fun onlineFriendUuids(uuid: UUID): @UnmodifiableView ObjectSet<UUID>

    /**
     * Sends a friend request from the player identified by [uuid] to [target].
     *
     * @throws IllegalArgumentException if [uuid] and [target] are the same player
     */
    public suspend fun sendFriendRequest(uuid: UUID, target: UUID): FriendRequestCreateResult

    /** Revokes the friend request the player identified by [uuid] sent to [target]. */
    public suspend fun revokeFriendRequest(uuid: UUID, target: UUID): FriendRequestRemoveResult

    /** Accepts the friend request the player identified by [uuid] received from [sender]. */
    public suspend fun acceptFriendRequest(uuid: UUID, sender: UUID): FriendRequestStateResult

    /** Declines the friend request the player identified by [uuid] received from [sender]. */
    public suspend fun declineFriendRequest(uuid: UUID, sender: UUID): FriendRequestStateResult

    /** Whether the player identified by [uuid] sent a pending friend request to [target]. */
    public fun hasSentFriendRequest(uuid: UUID, target: UUID): Boolean

    /** Whether the player identified by [uuid] received a pending friend request from [sender]. */
    public fun hasReceivedFriendRequest(uuid: UUID, sender: UUID): Boolean

    /** The friendship of the player identified by [uuid] with [friend], or `null`. */
    public fun findFriendship(uuid: UUID, friend: UUID): Friendship?

    /** Whether the player identified by [uuid] is friends with [friend]. */
    public fun hasFriendship(uuid: UUID, friend: UUID): Boolean

    /** Ends the friendship of the player identified by [uuid] with [friend]. */
    public suspend fun removeFriendship(uuid: UUID, friend: UUID): FriendshipRemoveResult

    /** Whether the player identified by [uuid] is notified when friends join or leave. */
    public fun friendNotificationsEnabled(uuid: UUID): Boolean

    /** Whether the player identified by [uuid] hears a sound with friend notifications. */
    public fun friendSoundsEnabled(uuid: UUID): Boolean

    /** Whether the player identified by [uuid] is notified about friend requests they receive. */
    public fun friendRequestNotificationsEnabled(uuid: UUID): Boolean

    public companion object : SurfFriendsApi by instance {
        public val INSTANCE: SurfFriendsApi get() = instance
    }
}
