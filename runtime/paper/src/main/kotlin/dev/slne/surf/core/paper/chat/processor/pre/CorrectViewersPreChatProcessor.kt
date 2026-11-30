package dev.slne.surf.core.paper.chat.processor.pre

import dev.slne.surf.api.core.messages.adventure.uuidOrNull
import dev.slne.surf.core.api.chat.message.MessageContext
import dev.slne.surf.core.api.chat.processor.PreChatProcessor
import dev.slne.surf.core.core.client.chat.processor.ProcessorOrder
import dev.slne.surf.core.core.client.chat.service.IgnoreService
import dev.slne.surf.core.paper.chat.util.isConsole
import java.util.*

object CorrectViewersPreChatProcessor : PreChatProcessor {
    override val order = ProcessorOrder.CORRECT_VIEWERS

    override fun process(context: MessageContext): MessageContext {
        val sender = context.messageData.sender
        context.viewers.removeIf { it.isConsole() || isIgnored(it.uuidOrNull(), sender) }

        return context
    }

    private fun isIgnored(viewer: UUID?, sender: UUID): Boolean {
        return viewer != null && IgnoreService.blocksMessage(viewer, sender)
    }
}