package dev.slne.surf.core.i18n

import com.ibm.icu.util.ULocale
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.i18n.text.TextRenderer
import net.kyori.adventure.text.Component

/**
 * Turns translation keys into components using the texts of a [TranslationBundle].
 *
 * A key is looked up in the requested language, then in [fallbackLanguage]. The text found is
 * rendered with the plural rules and number format of the language it was found in. If neither
 * language has the key, the key itself is rendered as unstyled text.
 *
 * Instances are thread-safe and always read the current contents of the bundle.
 *
 * @property bundle the texts to translate with
 * @property fallbackLanguage the language used when the requested one has no text for a key
 */
class Translator(
    val bundle: TranslationBundle,
    val fallbackLanguage: String = Languages.FALLBACK,
) {

    /** Renders the parsed texts. */
    private val renderer = TextRenderer()

    /** The locales already resolved, by language code. */
    private val locales = java.util.concurrent.ConcurrentHashMap<String, ULocale>()

    /**
     * Translates a key.
     *
     * A placeholder value may be a component, which is inserted unchanged, a number, which is
     * formatted for the language and can drive plural choices, or any other object, whose
     * `toString()` is inserted as plain text.
     *
     * @param key the translation key
     * @param language the language code, for example `de` or `en`
     * @param placeholders the placeholder values by name
     * @return the rendered text, or the key as unstyled text if no text exists
     */
    fun translate(key: String, language: String, placeholders: Map<String, Any?>): Component {
        val requested = bundle.parsed(language, key)
        if (requested != null) return renderer.render(requested, localeOf(language), placeholders)
        val fallback = bundle.parsed(fallbackLanguage, key) ?: return buildText { text(key) }
        return renderer.render(fallback, localeOf(fallbackLanguage), placeholders)
    }

    /**
     * Translates a key with placeholder values given as pairs.
     *
     * @param key the translation key
     * @param language the language code
     * @param placeholders the placeholder values as name-value pairs; a later pair with the same
     *        name overrides an earlier one
     * @return the rendered text, or the key as unstyled text if no text exists
     * @see translate
     */
    fun translate(key: String, language: String, vararg placeholders: Pair<String, Any?>): Component =
        translate(key, language, placeholders.toMap())

    /**
     * Returns the stored text of a key as plain text, without parsing or rendering it, falling
     * back like [translate]. Meant for texts that are no messages, such as a date pattern.
     *
     * @param key the translation key
     * @param language the language code
     * @return the text, or the key if no text exists
     */
    fun raw(key: String, language: String): String =
        bundle.text(language, key) ?: bundle.text(fallbackLanguage, key) ?: key

    /**
     * Returns the locale a language code stands for.
     *
     * @param language a BCP 47 language tag; `_` is accepted in place of `-`
     * @return the locale
     */
    private fun localeOf(language: String): ULocale =
        locales.computeIfAbsent(language) { ULocale.forLanguageTag(it.replace('_', '-')) }

    /** Holds the default fallback language. */
    companion object {

        /** The language every key is expected to exist in. */
        const val DEFAULT_FALLBACK_LANGUAGE: String = Languages.FALLBACK
    }
}
