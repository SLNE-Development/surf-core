package dev.slne.surf.core.api.friends.result

import dev.slne.surf.api.core.serializer.java.uuid.SerializableUUID
import kotlinx.serialization.Serializable

@Serializable
public sealed class FriendRequestRemoveResult {
    @Serializable
    public object Success : FriendRequestRemoveResult()

    @Serializable
    public data class NotSentFriendRequest(
        val targetUuid: SerializableUUID
    ) : FriendRequestRemoveResult()
}