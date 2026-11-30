package dev.slne.surf.core.paper.chat.processor.pre

import dev.slne.surf.core.api.chat.message.MessageContext
import dev.slne.surf.core.api.chat.message.MessageType
import dev.slne.surf.core.api.chat.processor.PreChatProcessor
import dev.slne.surf.core.core.client.chat.processor.ProcessorOrder
import dev.slne.surf.core.paper.chat.message.MessageFormatter

object FormatPreChatProcessor : PreChatProcessor {
    override val order = ProcessorOrder.FORMAT

    override fun process(context: MessageContext): MessageContext {
        val data = context.messageData

        if (data.type == MessageType.GLOBAL) {
            val hasMention = MessageFormatter.hasMention(data.plainMessage)

            context.render = { viewerUuid, _ ->
                MessageFormatter.formatGlobal(data, viewerUuid, hasMention)
            }
        }

        return context
    }
}
