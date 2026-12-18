package dev.slne.surf.core.api.friends.result

import dev.slne.surf.api.core.serializer.java.uuid.SerializableUUID
import kotlinx.serialization.Serializable

@Serializable
public sealed class FriendshipRemoveResult {
    @Serializable
    public object Success : FriendshipRemoveResult()

    @Serializable
    public data class NotFriends(
        val targetUuid: SerializableUUID
    ) : FriendshipRemoveResult()

}