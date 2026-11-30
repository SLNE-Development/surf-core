package dev.slne.surf.core.api.chat.processor

import dev.slne.surf.core.api.chat.message.MessageContext

fun interface PostChatProcessor {
    suspend fun process(messageContext: MessageContext)
}