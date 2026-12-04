package dev.slne.surf.core.core.client.chat.message

import dev.slne.surf.core.api.chat.message.MessageData
import dev.slne.surf.core.api.chat.message.MessageType
import dev.slne.surf.core.core.client.chat.message.MessageValidationError
import dev.slne.surf.core.core.client.chat.message.MessageValidationResult
import dev.slne.surf.core.core.client.chat.config.chatConfig
import dev.slne.surf.core.core.client.chat.platform.ChatPlatform
import dev.slne.surf.core.core.client.chat.service.FunctionalityService
import dev.slne.surf.core.core.client.chat.util.hasPermission
import dev.slne.surf.core.core.common.permission.CorePermissions
import java.util.UUID

/** Whether [message] has more than [maxInRow] upper case characters in a row; exactly [maxInRow] is allowed. */
fun hasTooManyCapsInARow(message: String, maxInRow: Int): Boolean {
    var consecutiveCaps = 0

    for (char in message) {
        if (char.isUpperCase()) {
            consecutiveCaps++
            if (consecutiveCaps > maxInRow) {
                return true
            }
        } else {
            consecutiveCaps = 0
        }
    }

    return false
}

/**
 * Whether a message of [type] is rejected because the chat of this server is switched off
 * ([localChatEnabled] `false`): only global chat messages are, and only for senders without the
 * bypass ([hasBypass] is asked only then).
 */
inline fun isBlockedByDisabledChat(type: MessageType, localChatEnabled: Boolean, hasBypass: () -> Boolean): Boolean =
    type == MessageType.GLOBAL && !localChatEnabled && !hasBypass()

/**
 * Validates a [message] of [type]. The auto disabling and the disabled chat have bypasses of
 * their own ([autoDisabled] and [bypassesDisabledChat] account for them); the filter bypass
 * ([bypassesFilter]) only skips the content checks (capitals, empty message).
 */
inline fun validateMessage(
    type: MessageType,
    message: String,
    maxUppercaseCharsInRow: Int,
    bypassesFilter: Boolean,
    autoDisabled: () -> Boolean,
    localChatEnabled: Boolean,
    bypassesDisabledChat: () -> Boolean,
): MessageValidationResult {
    if (autoDisabled()) {
        return MessageValidationResult.Failure(MessageValidationError.AutoDisabled())
    }

    if (isBlockedByDisabledChat(type, localChatEnabled, bypassesDisabledChat)) {
        return MessageValidationResult.Failure(MessageValidationError.ChatDisabled())
    }

    if (bypassesFilter) {
        return MessageValidationResult.Success()
    }

    if (hasTooManyCapsInARow(message, maxUppercaseCharsInRow)) {
        return MessageValidationResult.Failure(MessageValidationError.TooManyCaps())
    }

    if (message.isBlank()) {
        return MessageValidationResult.Failure(MessageValidationError.EmptyContent())
    }

    return MessageValidationResult.Success()
}

object MessageValidator {
    fun validate(messageData: MessageData): MessageValidationResult {
        val sender = messageData.sender

        return validateMessage(
            type = messageData.type,
            message = messageData.plainMessage,
            maxUppercaseCharsInRow = chatConfig.spamConfig.maxUppercaseCharsInRow,
            bypassesFilter = sender.hasPermission(CorePermissions.Chat.BYPASS_FILTER),
            autoDisabled = { checkAutoDisabling(sender) },
            localChatEnabled = FunctionalityService.getFunctionalities().localChatEnabled,
            bypassesDisabledChat = { sender.hasPermission(CorePermissions.Chat.BYPASS_FUNCTIONALITY) },
        )
    }

    fun checkAutoDisabling(player: UUID): Boolean {
        val config = chatConfig.autoDisablingConfig

        return config.enabled
                && ChatPlatform.onlinePlayerCount() > config.maximumPlayersBeforeDisable
                && !player.hasPermission(CorePermissions.Chat.BYPASS_DISABLING)
    }
}
