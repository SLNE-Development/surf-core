package dev.slne.surf.core.api.chat.entry

import dev.slne.surf.api.core.serializer.java.datetime.datetime.offset.SerializableOffsetDateTime
import dev.slne.surf.api.core.serializer.java.uuid.SerializableUUID
import dev.slne.surf.core.api.chat.message.MessageType
import dev.slne.surf.core.api.player.SurfPlayer
import kotlinx.serialization.Serializable

@Serializable
public data class HistoryEntry(
    val messageUuid: SerializableUUID,
    val senderUuid: SerializableUUID,
    val receiverUuid: SerializableUUID?,
    val messageType: MessageType,
    val sentAt: SerializableOffsetDateTime,
    val message: String,
    val server: String,
    val deleted: Boolean,
    val deletedAt: SerializableOffsetDateTime? = null,
    val deletedBy: SerializableUUID? = null,
    val deletionReason: String? = null
) {
    public fun sender(): SurfPlayer = SurfPlayer(senderUuid)
    public fun receiver(): SurfPlayer? = receiverUuid?.let(::SurfPlayer)
}