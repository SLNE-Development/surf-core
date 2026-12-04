package dev.slne.surf.core.core.client.chat.processor.post

import dev.slne.surf.core.api.chat.message.MessageContext
import dev.slne.surf.core.api.chat.processor.PostChatProcessor
import dev.slne.surf.core.core.client.chat.service.HistoryService

/**
 * Writes sent messages to the chat history. A message a pre processor (or another plugin) blocked
 * was never seen by anyone and is not logged, so the lookup only shows what players actually saw.
 */
object LogPostChatProcessor : PostChatProcessor {
    override suspend fun process(messageContext: MessageContext) {
        if (messageContext.isCancelled) {
            return
        }

        HistoryService.logMessage(messageContext.messageData)
    }
}
