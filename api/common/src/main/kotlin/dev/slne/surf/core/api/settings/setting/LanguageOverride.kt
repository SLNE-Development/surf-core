package dev.slne.surf.core.api.settings.setting

/**
 * The language a player chose for surf-core's texts (setting `language:override`).
 *
 * @property language the language code, `null` for [AUTO]
 * @property displayName the name of the language in itself, lower case; `/language` accepts and
 * suggests it
 */
enum class LanguageOverride(val language: String?, val displayName: String) {
    /** The language of the client: German for every German locale, English otherwise. */
    AUTO(null, "auto"),

    /** Always German. */
    DE("de", "deutsch"),

    /** Always English. */
    EN("en", "english");

    companion object {
        /** The constant whose [displayName] is [name], `null` if there is none; case is ignored. */
        fun byDisplayName(name: String): LanguageOverride? =
            entries.firstOrNull { it.displayName.equals(name, ignoreCase = true) }
    }
}
