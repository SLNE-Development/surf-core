package dev.slne.surf.core.api.friends

import dev.slne.surf.core.api.friends.model.FriendRequest
import dev.slne.surf.core.api.friends.model.Friendship
import dev.slne.surf.core.api.friends.result.FriendRequestCreateResult
import dev.slne.surf.core.api.friends.result.FriendRequestRemoveResult
import dev.slne.surf.core.api.friends.result.FriendRequestStateResult
import dev.slne.surf.core.api.friends.result.FriendshipRemoveResult
import it.unimi.dsi.fastutil.objects.ObjectSet
import java.util.*
import org.jetbrains.annotations.UnmodifiableView

/** Friendships and friend requests of a single player. See [SurfFriendsApi]. */
public interface FriendsCapability {
    public val uuid: UUID

    /** The pending friend requests this player received. */
    public val receivedFriendRequests: @UnmodifiableView ObjectSet<FriendRequest>
        get() = SurfFriendsApi.receivedFriendRequests(uuid)

    /** The pending friend requests this player sent. */
    public val sentFriendRequests: @UnmodifiableView ObjectSet<FriendRequest>
        get() = SurfFriendsApi.sentFriendRequests(uuid)

    /** The friendships of this player, seen from their side. */
    public val friendships: @UnmodifiableView ObjectSet<Friendship>
        get() = SurfFriendsApi.friendships(uuid)

    /** The friends of this player that are online anywhere in the network. */
    public val onlineFriendUuids: @UnmodifiableView ObjectSet<UUID>
        get() = SurfFriendsApi.onlineFriendUuids(uuid)

    /** Whether this player is notified when friends join or leave. */
    public val friendNotificationsEnabled: Boolean
        get() = SurfFriendsApi.friendNotificationsEnabled(uuid)

    /** Whether this player hears a sound with friend notifications. */
    public val friendSoundsEnabled: Boolean
        get() = SurfFriendsApi.friendSoundsEnabled(uuid)

    /** Whether this player is notified about friend requests they receive. */
    public val friendRequestNotificationsEnabled: Boolean
        get() = SurfFriendsApi.friendRequestNotificationsEnabled(uuid)

    /** Sends a friend request from this player to [target]. */
    public suspend fun sendFriendRequest(target: UUID): FriendRequestCreateResult =
        SurfFriendsApi.sendFriendRequest(uuid, target)

    /** Revokes the friend request this player sent to [target]. */
    public suspend fun revokeFriendRequest(target: UUID): FriendRequestRemoveResult =
        SurfFriendsApi.revokeFriendRequest(uuid, target)

    /** Accepts the friend request this player received from [sender]. */
    public suspend fun acceptFriendRequest(sender: UUID): FriendRequestStateResult =
        SurfFriendsApi.acceptFriendRequest(uuid, sender)

    /** Declines the friend request this player received from [sender]. */
    public suspend fun declineFriendRequest(sender: UUID): FriendRequestStateResult =
        SurfFriendsApi.declineFriendRequest(uuid, sender)

    /** Whether this player sent a pending friend request to [target]. */
    public fun hasSentFriendRequest(target: UUID): Boolean =
        SurfFriendsApi.hasSentFriendRequest(uuid, target)

    /** Whether this player received a pending friend request from [sender]. */
    public fun hasReceivedFriendRequest(sender: UUID): Boolean =
        SurfFriendsApi.hasReceivedFriendRequest(uuid, sender)

    /** The friendship of this player with [friend], or `null`. */
    public fun findFriendship(friend: UUID): Friendship? = SurfFriendsApi.findFriendship(uuid, friend)

    /** Whether this player is friends with [friend]. */
    public fun hasFriendship(friend: UUID): Boolean = SurfFriendsApi.hasFriendship(uuid, friend)

    /** Ends the friendship of this player with [friend]. */
    public suspend fun removeFriendship(friend: UUID): FriendshipRemoveResult =
        SurfFriendsApi.removeFriendship(uuid, friend)
}
