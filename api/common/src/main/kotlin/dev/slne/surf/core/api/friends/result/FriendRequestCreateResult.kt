package dev.slne.surf.core.api.friends.result

import dev.slne.surf.api.core.serializer.java.uuid.SerializableUUID
import dev.slne.surf.core.api.friends.model.FriendRequest
import kotlin.time.Duration
import kotlinx.serialization.Serializable

@Serializable
sealed class FriendRequestCreateResult {
    @Serializable
    data class Success(
        val friendRequest: FriendRequest
    ) : FriendRequestCreateResult()

    @Serializable
    data class AlreadySentFriendRequest(
        val targetUuid: SerializableUUID
    ) : FriendRequestCreateResult()

    @Serializable
    data class AlreadyFriends(
        val targetUuid: SerializableUUID
    ) : FriendRequestCreateResult()

    @Serializable
    data class AlreadyReceivedFriendRequest(
        val targetUuid: SerializableUUID
    ) : FriendRequestCreateResult()

    /**
     * The sender may not send the target another request for [remaining], because the target
     * declined or the sender withdrew an earlier request.
     */
    @Serializable
    data class OnCooldown(
        val targetUuid: SerializableUUID,
        val remaining: Duration
    ) : FriendRequestCreateResult()

    /**
     * One of both players ignores the other, or the target never joined the network. Deliberately
     * carries no detail, so the sender cannot tell this apart from other reasons the request could
     * not be delivered.
     */
    @Serializable
    data class Blocked(
        val targetUuid: SerializableUUID
    ) : FriendRequestCreateResult()

    /**
     * The target turned off the setting
     * [SettingKeys.FRIEND_REQUESTS][dev.slne.surf.core.api.settings.setting.SettingKeys.FRIEND_REQUESTS]
     * and accepts no friend requests.
     */
    @Serializable
    data class RequestsDisabled(
        val targetUuid: SerializableUUID
    ) : FriendRequestCreateResult()
}
