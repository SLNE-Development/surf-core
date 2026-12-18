package dev.slne.surf.core.api.chat.message

import kotlinx.serialization.Serializable

@Serializable
@JvmInline
public value class MessageType(public val value: String) {
    public companion object {
        public val GLOBAL: MessageType = MessageType("GLOBAL")
        public val TEAM: MessageType = MessageType("TEAM")
        public val DIRECT: MessageType = MessageType("DIRECT")
    }
}