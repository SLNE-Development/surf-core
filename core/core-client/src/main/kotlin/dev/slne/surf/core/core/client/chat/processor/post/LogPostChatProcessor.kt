package dev.slne.surf.core.core.client.chat.processor.post

import dev.slne.surf.core.api.chat.message.MessageContext
import dev.slne.surf.core.api.chat.processor.PostChatProcessor
import dev.slne.surf.core.core.client.chat.service.HistoryService

object LogPostChatProcessor : PostChatProcessor {
    override suspend fun process(messageContext: MessageContext) {
        HistoryService.logMessage(messageContext.messageData)
    }
}
