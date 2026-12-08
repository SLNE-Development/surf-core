package dev.slne.surf.core.core.client.chat.message

import dev.slne.surf.core.api.i18n.SurfTranslationsApi
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component

/**
 * Why a message failed validation.
 *
 * The error is language-neutral: [id] identifies it, [translationKey] is the surf-core text the
 * sender sees (`chat.reject.*`, a complete message with the error prefix). Render it for the
 * receiver with [errorMessage] (`error.errorMessage(player)`) or
 * `SurfTranslationsApi.translate(language, error.translationKey)`.
 *
 * @property translationKey the key of the message shown to the sender
 * @property id a short, stable, English identifier of the error (`empty-content`, …)
 */
sealed class MessageValidationError(val translationKey: String, val id: String) {

    /** The message for the sender, rendered in [language] (`de`, `en`). */
    fun errorMessage(language: String): Component = SurfTranslationsApi.translate(language, translationKey)

    /** The message for [audience], rendered in its language. */
    fun errorMessage(audience: Audience): Component = SurfTranslationsApi.translate(audience, translationKey)

    /**
     * The message in German, the fallback language. Kept for plugins compiled against surf-core
     * before 3.0.3; since then it is the translated text (with the error prefix), not a fixed
     * component.
     */
    @Deprecated(
        "Render the message in the receiver's language",
        ReplaceWith("errorMessage(audience)"),
    )
    val errorMessage: Component
        get() = errorMessage(FALLBACK_LANGUAGE)

    /** Was a German, human-readable name; now the same as [id]. */
    @Deprecated("Use id, a stable identifier, or translate translationKey for a text", ReplaceWith("id"))
    val name: String
        get() = id

    class EmptyContent : MessageValidationError("chat.reject.empty", "empty-content")

    class TooManyCaps : MessageValidationError("chat.reject.too-many-caps", "too-many-caps")

    /** Writing is disabled automatically, for example because too many players are online. */
    class AutoDisabled : MessageValidationError("chat.reject.auto-disabled", "auto-disabled")

    /** The chat is disabled on this server. */
    class ChatDisabled : MessageValidationError("chat.reject.chat-disabled", "chat-disabled")

    private companion object {
        const val FALLBACK_LANGUAGE = "de"
    }
}
