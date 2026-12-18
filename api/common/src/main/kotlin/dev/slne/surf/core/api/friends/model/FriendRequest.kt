package dev.slne.surf.core.api.friends.model

import dev.slne.surf.api.core.serializer.java.datetime.datetime.offset.SerializableOffsetDateTime
import dev.slne.surf.api.core.serializer.java.uuid.SerializableUUID
import dev.slne.surf.core.api.player.SurfPlayer
import kotlinx.serialization.Serializable

@Serializable
public data class FriendRequest(
    val senderUuid: SerializableUUID,
    val targetUuid: SerializableUUID,
    val createdAt: SerializableOffsetDateTime
) {
    val sender: SurfPlayer get() = SurfPlayer(senderUuid)
    val target: SurfPlayer get() = SurfPlayer(targetUuid)
}
