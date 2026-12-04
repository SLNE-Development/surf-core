package dev.slne.surf.core.core.client.chat.processor.post

import dev.slne.surf.core.api.chat.message.MessageContext
import dev.slne.surf.core.api.chat.message.MessageData
import dev.slne.surf.core.api.chat.message.MessageType
import dev.slne.surf.core.api.chat.processor.PostChatProcessor
import dev.slne.surf.core.core.client.SurfCoreClient.redisApi
import dev.slne.surf.core.core.client.chat.message.format.formatPmSpy
import dev.slne.surf.core.core.client.chat.platform.ChatPlatform
import dev.slne.surf.core.core.client.chat.redis.event.PrivateMessageSpyRedisEvent
import dev.slne.surf.core.core.client.chat.service.SpyService
import dev.slne.surf.core.core.client.util.hasNetworkPermission
import dev.slne.surf.core.core.common.permission.CorePermissions
import java.util.*

/**
 * Shows delivered private messages to the spies of their sender or receiver, wherever in the
 * network those spies are. A private message a pre processor blocked (ignore, filter, ...) was
 * never delivered and is not shown.
 */
object PrivateMessageSpyPostChatProcessor : PostChatProcessor {
    override suspend fun process(messageContext: MessageContext) {
        if (!showsToSpies(messageContext)) {
            return
        }

        val messageData = messageContext.messageData
        val spies = SpyService.spiesOf(messageData.sender, messageData.receiver)

        if (spies.isEmpty()) {
            return
        }

        // Team members cannot be spied on, neither as sender nor as receiver.
        val receiver = messageData.receiver
        if (hasNetworkPermission(messageData.sender, CorePermissions.Chat.BYPASS_SPY) ||
            (receiver != null && hasNetworkPermission(receiver, CorePermissions.Chat.BYPASS_SPY))
        ) {
            return
        }

        // Handled by every server including this one, see ChatRedisListener.
        redisApi.publishEvent(PrivateMessageSpyRedisEvent(messageData, spies.toList())).await()
    }

    /** Whether the message of [context] is shown to spies: delivered private messages only. */
    fun showsToSpies(context: MessageContext): Boolean =
        !context.isCancelled && context.messageData.type == MessageType.DIRECT

    /**
     * Shows [messageData] to the [spies] on this server who still have the spy permission; a spy
     * without it stops spying altogether.
     */
    suspend fun showToLocalSpies(messageData: MessageData, spies: Collection<UUID>) {
        val localSpies = SpyService.authorizedSpies(spies.filter(ChatPlatform::isOnline)) {
            ChatPlatform.hasPermission(it, CorePermissions.Chat.TEAM_SPY)
        }

        for (spy in localSpies) {

            ChatPlatform.sendMessage(spy, formatPmSpy(messageData, spy))
        }
    }
}
