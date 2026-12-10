package dev.slne.surf.core.paper.chat.service

import dev.slne.surf.api.core.messages.adventure.text
import dev.slne.surf.api.core.util.mutableObjectSetOf
import dev.slne.surf.api.paper.nms.NmsUseWithCaution
import dev.slne.surf.api.paper.nms.bridges.SurfPaperNmsPlayerBridge
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.chat.message.MessageContext
import dev.slne.surf.core.api.chat.message.MessageData
import dev.slne.surf.core.api.chat.message.MessageType
import dev.slne.surf.core.api.settings.SurfSettingsApi
import dev.slne.surf.core.api.settings.setting.SettingKeys
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.chat.message.format.formatIncomingPm
import dev.slne.surf.core.core.client.chat.message.format.formatOutgoingPm
import dev.slne.surf.core.core.client.chat.processor.launchPostProcessors
import dev.slne.surf.core.core.client.chat.processor.runPreProcessors
import dev.slne.surf.core.core.client.chat.redis.rpc.SendDirectMessageHandledRedisResponse
import dev.slne.surf.core.core.client.chat.redis.rpc.SendDirectMessageRedisRequest
import dev.slne.surf.core.core.client.chat.redis.rpc.SignedChatMessage
import dev.slne.surf.core.core.client.chat.service.DirectMessagePrivacy
import dev.slne.surf.core.core.client.chat.service.ReplyCache
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.i18n.Languages
import dev.slne.surf.core.core.client.util.undeliverableMessage
import dev.slne.surf.core.core.common.player.nameOrUuid
import dev.slne.surf.core.paper.chat.util.schedulePingSound
import java.time.OffsetDateTime
import java.util.*
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import net.kyori.adventure.chat.SignedMessage
import org.bukkit.Bukkit
import org.bukkit.entity.Player

/**
 * Sends signed direct messages (`/msg`, `/reply`) to players on this or another server.
 */
@OptIn(NmsUseWithCaution::class)
object DirectMessageSender {
    suspend fun sendMessage(sender: Player, message: SignedMessage, targetUuid: UUID) {
        DirectMessagePrivacy.refusal(targetUuid, sender.uniqueId)?.let { refusal ->
            sender.sendMessage(SurfTranslations.translate(sender.uniqueId, refusal.messageKey))
            return
        }

        val preProcessed = runPreProcessors(
            MessageContext(createMessageData(sender, message, targetUuid), false, mutableObjectSetOf())
        )
        val messageData = preProcessed.messageData

        if (preProcessed.isCancelled) {
            sender.sendMessage(undeliverableMessage(SurfTranslations.language(sender.uniqueId)))
        } else {
            deliver(sender, message, messageData, targetUuid)
            // Right after the delivery: /r must not depend on the post processors (OpenAI, ...).
            rememberReplyTargets(sender.uniqueId, targetUuid)
        }

        // In the background: the command must not wait for the history, OpenAI and the spies.
        launchPostProcessors(MessageContext(messageData, preProcessed.isCancelled, mutableObjectSetOf()))
    }

    /**
     * Shows a direct message forwarded from another server to its receiver on this server.
     *
     * @return whether the receiver is online here, i.e. this server handled the message
     */
    suspend fun receiveRemoteMessage(data: MessageData, signed: SignedChatMessage): Boolean {
        val target = data.receiver?.let { Bukkit.getPlayer(it) } ?: return false

        if (!DirectMessagePrivacy.accepts(target.uniqueId, data.sender)) {
            return true
        }

        pingIfEnabled(target)
        // The sender's server cannot know the receiver's language: render the content here.
        val content = formatIncomingPm(data, SurfTranslations.language(target.uniqueId))
        SignedMessageSender.showRemoteSignedMessage(
            target,
            data.sender,
            data.senderUser().nameOrUuid(),
            signed.copy(unsignedContent = content)
        )

        return true
    }

    private fun createMessageData(sender: Player, message: SignedMessage, targetUuid: UUID) = MessageData(
        message.unsignedContent() ?: text(message.message()),
        UUID.randomUUID(),
        sender.uniqueId,
        targetUuid,
        OffsetDateTime.now(),
        SurfCoreApi.getCurrentServerName(),
        // Without it the AI moderation and the delete button cannot remove the message.
        message.signature(),
        MessageType.DIRECT
    )

    private suspend fun deliver(
        sender: Player,
        message: SignedMessage,
        messageData: MessageData,
        targetUuid: UUID
    ) {
        SurfPaperNmsPlayerBridge.sendSignedMessageWithChangedContent(
            sender,
            message,
            SurfPaperNmsPlayerBridge.getPaperRawChatType().bind(sender.name()),
            formatOutgoingPm(messageData, SurfTranslations.language(sender.uniqueId))
        )

        val target = Bukkit.getPlayer(targetUuid)
        if (target != null) {
            sendOnSameServer(sender, target, messageData, message)
        } else {
            sendToOtherServer(sender, messageData, message)
        }
    }

    private suspend fun sendOnSameServer(
        sender: Player,
        target: Player,
        messageData: MessageData,
        signedMessage: SignedMessage,
    ) {
        if (!DirectMessagePrivacy.accepts(target.uniqueId, sender.uniqueId)) {
            return
        }

        pingIfEnabled(target)
        SignedMessageSender.sendLocalSignedMessage(
            sender,
            target,
            formatIncomingPm(messageData, SurfTranslations.language(target.uniqueId)),
            signedMessage
        )
    }

    private suspend fun sendToOtherServer(
        sender: Player,
        messageData: MessageData,
        signedMessage: SignedMessage,
    ) {
        // The receiving server renders the content again in the receiver's language, see receiveRemoteMessage.
        val content = formatIncomingPm(messageData, Languages.FALLBACK)
        SignedMessageSender.forwardToRemoteServer(sender, signedMessage, content) { wireMessage ->
            SurfCoreClient.redisApi.sendRequest<SendDirectMessageHandledRedisResponse>(
                SendDirectMessageRedisRequest(messageData, wireMessage),
            )
        }
    }

    private fun pingIfEnabled(target: Player) {
        if (SurfSettingsApi.getSettingValue(target.uniqueId, SettingKeys.CHAT_PINGS)) {
            target.schedulePingSound()
        }
    }

    private suspend fun rememberReplyTargets(sender: UUID, target: UUID) = coroutineScope {
        launch { ReplyCache.setLastTarget(sender, target) }
        launch { ReplyCache.setLastTarget(target, sender) }
    }
}
