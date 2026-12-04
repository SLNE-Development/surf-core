package dev.slne.surf.core.core.client.chat.processor.pre.validate

import dev.slne.surf.core.api.chat.message.MessageContext
import dev.slne.surf.core.api.chat.processor.PreChatProcessor
import dev.slne.surf.core.core.client.chat.config.chatConfig
import dev.slne.surf.core.core.client.chat.processor.ProcessorOrder
import dev.slne.surf.core.core.client.chat.util.hasPermission
import dev.slne.surf.core.core.client.chat.util.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.core.client.chat.util.AllowedLink
import dev.slne.surf.core.core.client.chat.util.ChatLinks

/**
 * The first link in [message] that none of [allowedDomains] allows, `null` if every link is
 * allowed. The entries of [allowedDomains] are hosts with an optional path prefix, see
 * [AllowedLink]; a link without a usable host is never allowed.
 */
fun findDisallowedLink(message: String, allowedDomains: List<String>): String? {
    var allowed: List<AllowedLink>? = null

    for (link in ChatLinks.find(message)) {
        val allowedLinks = allowed ?: allowedDomains.mapNotNull(AllowedLink::parse).also { allowed = it }

        if (allowedLinks.none { it.allows(link) }) {
            return link.text
        }
    }

    return null
}

object LinkPreChatProcessor : PreChatProcessor {
    override val order = ProcessorOrder.VALIDATE

    override fun process(context: MessageContext): MessageContext {
        val messageData = context.messageData

        if (context.messageData.sender.hasPermission(CorePermissions.Chat.BYPASS_FILTER)) {
            return context
        }

        if (findDisallowedLink(messageData.plainMessage, chatConfig.allowedDomains) != null) {
            messageData.sender.sendTranslated(ChatRejectionMessages.DISALLOWED_LINK)
            context.cancel()
        }

        return context
    }
}
