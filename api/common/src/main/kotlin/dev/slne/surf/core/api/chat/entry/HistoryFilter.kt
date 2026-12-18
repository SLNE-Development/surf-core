package dev.slne.surf.core.api.chat.entry

import dev.slne.surf.api.core.serializer.java.datetime.datetime.offset.SerializableOffsetDateTime
import dev.slne.surf.api.core.serializer.java.uuid.SerializableUUID
import dev.slne.surf.core.api.chat.message.MessageType
import kotlinx.serialization.Serializable


@Serializable
public data class HistoryFilter(
    val messageUuid: SerializableUUID?,
    val senderUuid: SerializableUUID?,
    val receiverUuid: SerializableUUID?,
    val messageType: MessageType?,
    val after: SerializableOffsetDateTime?,
    val server: String?,
    val deleted: Boolean?,
    val deletedBy: SerializableUUID?,
    /** The most entries returned, newest first; the microservice caps it at [MAX_LIMIT]. */
    val limit: Int = 100,
    /** Only messages whose text contains this, ignoring case. */
    val message: String? = null,
) {
    public companion object {
        /** The most entries one lookup returns, whatever [limit] asks for. */
        public const val MAX_LIMIT: Int = 500

        /** A filter that matches every message, with the default [limit] (100, newest first). */
        public fun empty(): HistoryFilter = HistoryFilter(null, null, null, null, null, null, null, null)
    }
}