package dev.slne.surf.core.minestom.chat.processor.pre

import dev.slne.surf.api.core.messages.adventure.uuidOrNull
import dev.slne.surf.core.api.chat.message.MessageContext
import dev.slne.surf.core.api.chat.processor.PreChatProcessor
import dev.slne.surf.core.core.client.chat.processor.ProcessorOrder
import dev.slne.surf.core.core.client.chat.service.IgnoreService
import java.util.*
import net.kyori.adventure.audience.Audience
import net.minestom.server.command.ConsoleSender

object CorrectViewersPreChatProcessor : PreChatProcessor {
    override val order = ProcessorOrder.CORRECT_VIEWERS

    override fun process(context: MessageContext): MessageContext {
        val sender = context.messageData.sender
        context.viewers.removeIf { it.isConsole() || isIgnored(it.uuidOrNull(), sender) }

        return context
    }

    private fun Audience.isConsole() = this is ConsoleSender

    private fun isIgnored(viewer: UUID?, sender: UUID): Boolean {
        return viewer != null && IgnoreService.blocksMessage(viewer, sender)
    }
}
