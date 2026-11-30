package dev.slne.surf.core.core.client.settings.menu

import dev.slne.surf.core.core.client.i18n.SurfTranslations
import net.kyori.adventure.key.Key

/**
 * A page of the settings menu. Its texts are the translation keys `settings.category.<id>.name`
 * and `settings.category.<id>.description`.
 *
 * @property icon the key of the item type shown for this category
 */
enum class SettingCategory(
    val id: String,
    val icon: Key,
) {
    CHAT("chat", Key.key("oak_sign")),
    CLAN("clan", Key.key("white_banner")),
    FRIENDS("friends", Key.key("poppy")),
    LOBBY("lobby", Key.key("compass")),
    GENERAL("general", Key.key("comparator")),
    ;

    /** The name of this category in [language], as plain text. */
    fun displayName(language: String) = SurfTranslations.translator.raw("settings.category.$id.name", language)

    /** The description of this category in [language], as plain text. */
    fun description(language: String) =
        SurfTranslations.translator.raw("settings.category.$id.description", language)
}
