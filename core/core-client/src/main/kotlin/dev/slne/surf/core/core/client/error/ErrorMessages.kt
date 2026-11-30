package dev.slne.surf.core.core.client.error

import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.i18n.Languages
import java.util.*
import net.kyori.adventure.text.Component

/**
 * The texts players see when something failed unexpectedly (keys `error.*`, see
 * `docs/translations.md`).
 */
object ErrorMessages {
    /** "Interner Fehler, Code ABCD1234": the answer of a command that failed unexpectedly. */
    const val INTERNAL_ERROR_KEY = "error.command.internal"

    /** Hover of [INTERNAL_ERROR_KEY]. */
    const val INTERNAL_ERROR_HOVER_KEY = "error.command.internal-hover"

    /** [INTERNAL_ERROR_KEY] with [code] in [language], with its hover. */
    fun internalError(language: String, code: String): Component =
        SurfTranslations.translate(language, INTERNAL_ERROR_KEY, "code" to code)
            .hoverEvent(SurfTranslations.translate(language, INTERNAL_ERROR_HOVER_KEY))

    /** [internalError] in the language of the player [uuid]. */
    fun internalError(uuid: UUID, code: String): Component = internalError(languageOf(uuid), code)

    /** The player's language; German if it cannot be determined (settings not loaded). */
    private fun languageOf(uuid: UUID): String =
        runCatching { SurfTranslations.language(uuid) }.getOrDefault(Languages.FALLBACK)
}
