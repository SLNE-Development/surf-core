package dev.slne.surf.core.api.i18n

import dev.slne.surf.api.core.util.requiredService
import java.util.*
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component

private val instance = requiredService<SurfTranslationsApi>()

/**
 * The texts of surf-core and of every plugin that registers its own (Paper, Minestom, Velocity).
 *
 * A plugin ships `i18n/<namespace>/de.yml` and `en.yml` in its jar (keys `<namespace>.<area>.<name>`,
 * the text format of surf-core), calls [registerTranslations] in its `onLoad`, and then renders its
 * keys like surf-core's own: in each receiver's language, editable live with
 * `/surfcore i18n set`, stored in the network's table `translations`. See `docs/translations.md`,
 * "Texts of other plugins".
 *
 * A placeholder value may be a `Component` (inserted unchanged, keeps its click and hover events),
 * a `Number` (formatted for the language, drives plurals) or anything else (inserted as text).
 * Where a key has no text, the key itself is shown.
 */
public interface SurfTranslationsApi {

    /**
     * Registers the texts of [namespace]: reads `i18n/<namespace>/<language>.yml` of every
     * supported language from [classLoader] (the plugin's own, `javaClass.classLoader`), makes
     * them available on this server at once and seeds them into the network's table in the
     * background (missing keys are inserted, unedited texts refreshed, edited texts kept).
     *
     * Every key must start with `<namespace>.`; surf-core's own namespaces (`common`, `friends`,
     * …) are refused. Registering a namespace again (a plugin reload) replaces its texts. A plugin
     * with several namespaces calls this once per namespace. Safe to call in `onLoad`.
     */
    public fun registerTranslations(namespace: String, classLoader: ClassLoader): TranslationRegistration

    /** The namespaces plugins registered on this server. */
    public fun registeredNamespaces(): Set<String>

    /** The languages texts exist in (`de`, `en`); German is the fallback of every lookup. */
    public val languages: List<String>

    /**
     * The language of [audience]: for a player their setting, else their client's language
     * (`de_*` → `de`, everything else `en`); German for consoles and command blocks.
     */
    public fun language(audience: Audience): String

    /**
     * The language of the player [uuid], for menus, item lore or dialogs prepared ahead. Players
     * not connected to this server get German unless their language setting is known here.
     */
    public fun language(uuid: UUID): String

    /** [key] rendered in the language of [audience] with [placeholders]. */
    public fun translate(audience: Audience, key: String, vararg placeholders: Pair<String, Any?>): Component

    /** [key] rendered in the language of the player [uuid] (online or not, see [language]). */
    public fun translate(uuid: UUID, key: String, vararg placeholders: Pair<String, Any?>): Component

    /** [key] rendered in [language] (`de`, `en`; anything else falls back to German). */
    public fun translate(language: String, key: String, vararg placeholders: Pair<String, Any?>): Component

    /** Sends [key] rendered in the language of [audience] with [placeholders]. */
    public fun sendTranslated(audience: Audience, key: String, vararg placeholders: Pair<String, Any?>): Unit =
        audience.sendMessage(translate(audience, key, *placeholders))

    /** Sends [key] rendered in [language] to [audience], e.g. one text to a whole group. */
    public fun sendTranslated(audience: Audience, language: String, key: String, vararg placeholders: Pair<String, Any?>): Unit =
        audience.sendMessage(translate(language, key, *placeholders))

    public companion object : SurfTranslationsApi by instance {
        public val INSTANCE: SurfTranslationsApi get() = instance
    }
}
