package dev.slne.surf.core.core.client.chat.processor.pre

import dev.slne.surf.core.api.chat.message.MessageContext
import dev.slne.surf.core.api.chat.message.MessageType
import dev.slne.surf.core.core.client.chat.platform.ChatPlatform
import dev.slne.surf.core.core.client.chat.processor.CommittingPreChatProcessor
import dev.slne.surf.core.core.client.chat.processor.ProcessorOrder
import dev.slne.surf.core.core.client.chat.service.SlowChatService
import dev.slne.surf.core.core.client.chat.util.sendTranslated

/**
 * Blocks global chat messages of players whose slow chat cooldown runs. The cooldown only starts
 * once the whole pipeline let a message pass, see [commit].
 */
object SlowChatPreChatProcessor : CommittingPreChatProcessor {
    override val order: Int = ProcessorOrder.SLOW_CHAT

    private fun applies(context: MessageContext) =
        context.messageData.type == MessageType.GLOBAL && ChatPlatform.isOnline(context.messageData.sender)

    override fun process(context: MessageContext): MessageContext {
        if (!applies(context)) {
            return context
        }

        val sender = context.messageData.sender

        if (!SlowChatService.mayChat(sender)) {
            sender.sendTranslated("chat.slowchat.wait")
            context.cancel()
        }

        return context
    }

    override fun commit(context: MessageContext) {
        if (applies(context)) {
            SlowChatService.startCooldown(context.messageData.sender)
        }
    }
}
