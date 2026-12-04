package dev.slne.surf.core.minestom.chat.processor.pre

import dev.slne.surf.core.api.chat.message.MessageContext
import dev.slne.surf.core.api.chat.message.MessageType
import dev.slne.surf.core.api.chat.processor.PreChatProcessor
import dev.slne.surf.core.core.client.chat.message.format.GlobalMessageClicks
import dev.slne.surf.core.core.client.chat.processor.ProcessorOrder
import dev.slne.surf.core.minestom.chat.message.MinestomMessageFormatter

object FormatPreChatProcessor : PreChatProcessor {
    override val order = ProcessorOrder.FORMAT

    override fun process(context: MessageContext): MessageContext {
        val data = context.messageData

        if (data.type == MessageType.GLOBAL) {
            val hasMention = MinestomMessageFormatter.hasMention(data.plainMessage)

            // Once per message: the buttons are shared by the copies of all viewers.
            val clicks = GlobalMessageClicks(data)

            context.render = { viewerUuid, _ ->
                MinestomMessageFormatter.formatGlobal(data, viewerUuid, hasMention, clicks)
            }
        }

        return context
    }
}
