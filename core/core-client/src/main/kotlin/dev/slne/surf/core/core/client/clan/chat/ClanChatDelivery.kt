package dev.slne.surf.core.core.client.clan.chat

import dev.slne.surf.api.core.messages.adventure.plain
import dev.slne.surf.api.core.util.mutableObjectSetOf
import dev.slne.surf.core.api.chat.message.MessageContext
import dev.slne.surf.core.api.chat.message.MessageData
import dev.slne.surf.core.api.chat.message.MessageType
import dev.slne.surf.core.api.clan.clan.Clan
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.api.settings.setting.SettingKeys
import dev.slne.surf.core.core.client.chat.platform.ChatPlatform
import dev.slne.surf.core.core.client.chat.processor.launchPostProcessors
import dev.slne.surf.core.core.client.chat.processor.runPreProcessors
import dev.slne.surf.core.core.client.util.prefixedName
import java.time.OffsetDateTime
import java.util.*
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import net.kyori.adventure.chat.SignedMessage
import net.kyori.adventure.text.Component
import dev.slne.surf.core.api.SurfCoreApi

/** The [MessageType] clan chat messages are logged and moderated as. */
val CLAN_CHAT_MESSAGE_TYPE = MessageType("CLAN_CHAT")

/**
 * `/clan chat`: runs [signedMessage] of [senderUuid] (called [senderName]) through the chat
 * pipeline like global chat and direct messages, so the validators (characters, links, spam) and
 * the other pre-chat processors apply, then delivers it to every member of [clan] and starts the
 * post-chat processors (history log, AI moderation) in the background. A processor that blocks the message tells
 * the sender why itself, as in global chat.
 *
 * @return whether the message was delivered
 */
suspend fun sendClanChat(
    senderUuid: UUID,
    senderName: String,
    clan: Clan,
    signedMessage: SignedMessage,
): Boolean {
    val data = MessageData(
        message = Component.text(signedMessage.message()),
        messageUuid = UUID.randomUUID(),
        sender = senderUuid,
        receiver = null,
        sentAt = OffsetDateTime.now(),
        server = SurfCoreApi.currentServer().name,
        signature = signedMessage.signature(),
        type = CLAN_CHAT_MESSAGE_TYPE,
    )

    val processed = runPreProcessors(MessageContext(data, false, mutableObjectSetOf()))
    val cancelled = processed.isCancelled

    if (!cancelled) {
        // A validator may have rewritten the text (e.g. filtered words): show that version.
        val formatted = formatClanChatMessage(processed.messageData.message.plain(), prefixedName(senderUuid, senderName))
        sendClanChatMessage(senderUuid, clan, signedMessage, formatted)
    }

    // In the background and isolated from each other: the command must not wait for the history
    // and OpenAI. The history entry comes first, the AI moderation marks it deleted.
    launchPostProcessors(MessageContext(processed.messageData, cancelled, mutableObjectSetOf()))

    return !cancelled
}

/**
 * Sends the clan chat message [signedMessage] of [senderUuid], shown as [formattedMessage], to
 * every member of [clan] on any server.
 *
 * Members who turned off [SettingKeys.CLAN_CHAT_MESSAGES] do not see it; that is checked by the
 * server hosting each member. The sender always sees their own message.
 */
suspend fun sendClanChatMessage(
    senderUuid: UUID,
    clan: Clan,
    signedMessage: SignedMessage,
    formattedMessage: Component
) = coroutineScope {
    for (member in clan.members) {
        val requiredSetting = SettingKeys.CLAN_CHAT_MESSAGES.name.takeIf { member.uuid != senderUuid }

        launch {
            ChatPlatform.sendSignedMessage(
                senderUuid,
                member.uuid,
                signedMessage,
                formattedMessage,
                requiredSetting
            )
        }
    }
}
