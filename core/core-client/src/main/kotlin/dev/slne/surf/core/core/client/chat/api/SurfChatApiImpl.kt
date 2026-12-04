package dev.slne.surf.core.core.client.chat.api

import com.google.auto.service.AutoService
import dev.slne.surf.core.api.chat.SurfChatApi
import dev.slne.surf.core.api.chat.entry.HistoryEntry
import dev.slne.surf.core.api.chat.entry.HistoryFilter
import dev.slne.surf.core.api.chat.entry.IgnoreListEntry
import dev.slne.surf.core.api.chat.message.MessageData
import dev.slne.surf.core.api.chat.message.redirector.MessageRedirector
import dev.slne.surf.core.api.chat.processor.PostChatProcessor
import dev.slne.surf.core.api.chat.processor.PreChatProcessor
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.chat.message.MessageRedirectorRegistry
import dev.slne.surf.core.core.client.chat.platform.ChatPlatform
import dev.slne.surf.core.core.client.chat.processor.ChatProcessorRegistry
import dev.slne.surf.core.core.client.chat.redis.event.DeleteRemoteMessageRedisEvent
import dev.slne.surf.core.core.client.chat.service.HistoryService
import dev.slne.surf.core.core.client.chat.service.IgnoreService
import it.unimi.dsi.fastutil.objects.ObjectList
import java.util.*
import net.kyori.adventure.chat.SignedMessage
import net.kyori.adventure.text.Component
import net.kyori.adventure.util.Services
import dev.slne.surf.core.api.SurfRegistration

@AutoService(SurfChatApi::class)
class SurfChatApiImpl : SurfChatApi, Services.Fallback {
    override fun registerChatProcessor(processor: PreChatProcessor): SurfRegistration {
        ChatProcessorRegistry.register(processor)
        return SurfRegistration.once { ChatProcessorRegistry.unregister(processor) }
    }

    override fun registerChatProcessor(processor: PostChatProcessor): SurfRegistration {
        ChatProcessorRegistry.register(processor)
        return SurfRegistration.once { ChatProcessorRegistry.unregister(processor) }
    }

    override fun registerMessageRedirector(redirector: MessageRedirector): SurfRegistration {
        MessageRedirectorRegistry.register(redirector)
        return SurfRegistration.once { MessageRedirectorRegistry.unregister(redirector) }
    }

    override fun cachedIgnoreList(uuid: UUID): List<IgnoreListEntry> =
        IgnoreService.getCachedIgnoreList(uuid)

    override suspend fun ignoreList(uuid: UUID): List<IgnoreListEntry> =
        IgnoreService.fetchIgnoreList(uuid)

    override fun deleteMessage(signature: SignedMessage.Signature) =
        ChatPlatform.deleteMessage(signature)

    override suspend fun deleteRemoteMessage(deleter: UUID?, messageData: MessageData) {
        messageData.signature?.let {
            SurfCoreClient.redisApi.publishEvent(DeleteRemoteMessageRedisEvent(it))
        }

        HistoryService.markDeleted(messageData.messageUuid, deleter, null)
    }

    override suspend fun lookupHistory(filter: HistoryFilter): ObjectList<HistoryEntry> =
        HistoryService.findHistoryEntry(filter)

    override suspend fun sendSignedMessage(
        senderUuid: UUID,
        targetUuid: UUID,
        signedMessage: SignedMessage,
        contentComponent: Component
    ) = ChatPlatform.sendSignedMessage(senderUuid, targetUuid, signedMessage, contentComponent)
}
