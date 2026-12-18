package dev.slne.surf.core.core.client.settings.command

import dev.slne.surf.core.api.settings.setting.LanguageOverride
import dev.slne.surf.core.api.settings.setting.SettingKeys
import dev.slne.surf.core.core.client.i18n.I18nPlatform
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.settings.service.SettingsService
import dev.slne.surf.core.i18n.Languages
import java.util.UUID
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component

/**
 * `/language <deutsch|english|auto>`: sets the setting `language:override` of the sender, the same
 * on every platform. Each language is named in itself, so a player finds theirs in the tab
 * completion whatever language they currently see.
 */
object LanguageCommand {
    /** The node name of the language argument. */
    const val ARGUMENT = "language"

    /** The literals the argument accepts and suggests: the [LanguageOverride.displayName]s. */
    val LITERALS: Array<String> = LanguageOverride.entries.map { it.displayName }.toTypedArray()

    /**
     * Sets the language of [playerUuid] to [override] and returns the confirmation, already in
     * the new language; [audience] hears about it if the save cannot reach the microservice.
     */
    fun set(playerUuid: UUID, audience: Audience, override: LanguageOverride): Component {
        val key = SettingKeys.LANGUAGE_OVERRIDE
        val setting = SettingsService.getSettingByName(key.name)
            ?: return SurfTranslations.translate(playerUuid, SettingsCommandMessages.NOT_FOUND_KEY)

        SettingsCommandActions.setValue(playerUuid, audience, setting, key.serialize(override))

        // The cache only changes once the value is stored, so the new language is resolved here.
        val language = override.language ?: Languages.ofLocale(I18nPlatform.INSTANCE.clientLocale(playerUuid))
        return when (override.language) {
            null -> SurfTranslations.translate(language, "settings.command.language-auto")
            else -> SurfTranslations.translate(
                language, "settings.command.language-changed",
                "language" to SurfTranslations.translate(language, "settings.option.language-${override.language}"),
            )
        }
    }
}
