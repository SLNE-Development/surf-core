package dev.slne.surf.core.core.client.chat.processor.pre

import dev.slne.surf.core.api.chat.message.MessageContext
import dev.slne.surf.core.api.chat.message.MessageType
import dev.slne.surf.core.api.chat.processor.PreChatProcessor
import dev.slne.surf.core.core.client.chat.platform.ChatPlatform
import dev.slne.surf.core.core.client.chat.processor.ProcessorOrder
import dev.slne.surf.core.core.client.chat.service.SlowChatService
import dev.slne.surf.core.core.client.chat.util.sendTranslated

object SlowChatPreChatProcessor : PreChatProcessor {
    override val order: Int = ProcessorOrder.SLOW_CHAT

    override fun process(context: MessageContext): MessageContext {
        if (context.messageData.type != MessageType.GLOBAL) {
            return context
        }

        val sender = context.messageData.sender

        if (!ChatPlatform.isOnline(sender)) {
            return context
        }

        if (!SlowChatService.checkPlayer(sender)) {
            sender.sendTranslated("chat.slowchat.wait")
            context.cancel()
            return context
        }

        return context
    }
}
