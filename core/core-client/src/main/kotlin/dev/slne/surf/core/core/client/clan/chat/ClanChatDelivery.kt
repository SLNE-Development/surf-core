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
import dev.slne.surf.core.core.client.chat.processor.runPostProcessors
import dev.slne.surf.core.core.client.chat.processor.runPreProcessors
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.util.prefixedName
import dev.slne.surf.core.core.client.util.undeliverableMessage
import java.time.OffsetDateTime
import java.util.*
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import net.kyori.adventure.chat.SignedMessage
import net.kyori.adventure.text.Component

/** The [MessageType] clan chat messages are logged and moderated as. */
val CLAN_CHAT_MESSAGE_TYPE = MessageType("CLAN_CHAT")

/**
 * `/clan chat`: runs [signedMessage] of [senderUuid] (called [senderName]) through the chat
 * pipeline like global chat and direct messages, so the validators (characters, links, spam) and
 * the other pre-chat processors apply, then delivers it to every member of [clan] and runs the
 * post-chat processors (history log, AI moderation).
 *
 * @return the message to show the sender when the pipeline blocked it, `null` once delivered
 */
suspend fun sendClanChat(
    senderUuid: UUID,
    senderName: String,
    clan: Clan,
    signedMessage: SignedMessage,
): Component? {
    val data = MessageData(
        message = Component.text(signedMessage.message()),
        messageUuid = UUID.randomUUID(),
        sender = senderUuid,
        receiver = null,
        sentAt = OffsetDateTime.now(),
        server = SurfServer.current().name,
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

    runPostProcessors(MessageContext(processed.messageData, cancelled, mutableObjectSetOf()))

    return if (cancelled) undeliverableMessage(SurfTranslations.language(senderUuid)) else null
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
