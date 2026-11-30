package dev.slne.surf.core.i18n

import java.util.*

/**
 * The languages surf-core ships texts in and how a client locale maps to one of them.
 */
object Languages {
    /** German, the language every key must exist in and the fallback of every lookup. */
    const val DE = "de"

    /** English, the language of every client whose locale is not German. */
    const val EN = "en"

    /** Every language a feature must ship texts in, see `docs/translations.md`. */
    val SUPPORTED: List<String> = listOf(DE, EN)

    /** The language a key is looked up in when the requested language lacks it. */
    const val FALLBACK = DE

    /**
     * The language of a client that reports [locale]: German for every German locale (`de_DE`,
     * `de_AT`, `de_CH`, …), English for everything else. Without a locale the player gets
     * [FALLBACK].
     */
    fun ofLocale(locale: Locale?): String = when {
        locale == null -> FALLBACK
        locale.language.equals(DE, ignoreCase = true) -> DE
        else -> EN
    }

    /** [language] if it is [SUPPORTED] (ignoring case), otherwise `null`. */
    fun supported(language: String): String? = SUPPORTED.firstOrNull { it.equals(language.trim(), ignoreCase = true) }
}
