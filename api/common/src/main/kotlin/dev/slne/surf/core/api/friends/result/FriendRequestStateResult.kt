package dev.slne.surf.core.api.friends.result

import dev.slne.surf.api.core.serializer.java.uuid.SerializableUUID
import kotlinx.serialization.Serializable

@Serializable
public sealed class FriendRequestStateResult {
    @Serializable
    public object Success : FriendRequestStateResult()

    @Serializable
    public data class NoFriendRequest(
        val targetUuid: SerializableUUID
    ) : FriendRequestStateResult()
}