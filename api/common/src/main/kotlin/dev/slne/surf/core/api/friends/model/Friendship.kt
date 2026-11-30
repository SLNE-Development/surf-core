package dev.slne.surf.core.api.friends.model

import dev.slne.surf.api.core.serializer.java.datetime.datetime.offset.SerializableOffsetDateTime
import dev.slne.surf.api.core.serializer.java.uuid.SerializableUUID
import dev.slne.surf.core.api.SurfCommunityPlayer
import kotlinx.serialization.Serializable

@Serializable
data class Friendship(
    val playerUuid: SerializableUUID,
    val friendUuid: SerializableUUID,
    val createdAt: SerializableOffsetDateTime
) {
    val player get() = SurfCommunityPlayer(playerUuid)
    val friend get() = SurfCommunityPlayer(friendUuid)
}
