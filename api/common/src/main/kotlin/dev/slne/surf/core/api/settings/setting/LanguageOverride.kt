package dev.slne.surf.core.api.settings.setting

/**
 * The language a player chose for surf-core's texts (setting `language:override`).
 *
 * @property language the language code, `null` for [AUTO]
 */
public enum class LanguageOverride(public val language: String?) {
    /** The language of the client: German for every German locale, English otherwise. */
    AUTO(null),

    /** Always German. */
    DE("de"),

    /** Always English. */
    EN("en"),
}
