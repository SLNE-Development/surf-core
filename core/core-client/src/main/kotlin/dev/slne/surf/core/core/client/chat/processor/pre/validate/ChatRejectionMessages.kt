package dev.slne.surf.core.core.client.chat.processor.pre.validate

import dev.slne.surf.core.api.chat.message.MessageValidationError

/**
 * The translation keys of what the sender sees when their chat message is rejected. Every
 * rejection is a failure, so every text starts with the error prefix, like every other failure
 * (docs/command-conventions.md).
 */
object ChatRejectionMessages {
    const val DISALLOWED_LINK = "chat.reject.link"
    const val ILLEGAL_CHARACTERS = "chat.reject.illegal-characters"
    const val REPEATED = "chat.reject.repeated"
    const val TOO_FAST = "chat.reject.too-fast"

    /** The key of the rejection for [error]; the texts of the API's errors are German only. */
    fun validationFailed(error: MessageValidationError): String = when (error) {
        is MessageValidationError.EmptyContent -> "chat.reject.empty"
        is MessageValidationError.TooManyCaps -> "chat.reject.too-many-caps"
        is MessageValidationError.AutoDisabled -> "chat.reject.auto-disabled"
        is MessageValidationError.ChatDisabled -> "chat.reject.chat-disabled"
    }
}
