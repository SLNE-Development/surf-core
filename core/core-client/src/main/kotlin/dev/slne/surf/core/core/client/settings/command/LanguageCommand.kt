package dev.slne.surf.core.core.client.settings.command

import dev.slne.surf.core.api.settings.setting.LanguageOverride
import dev.slne.surf.core.api.settings.setting.SettingKeys
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.settings.service.SettingsService
import java.util.*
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

    /** The literals the argument accepts and suggests, each with the language it selects. */
    val LITERALS: Map<String, LanguageOverride> = linkedMapOf(
        "deutsch" to LanguageOverride.DE,
        "english" to LanguageOverride.EN,
        "auto" to LanguageOverride.AUTO,
    )

    /** The language [literal] selects, `null` for an unknown literal; case is ignored. */
    fun parse(literal: String): LanguageOverride? = LITERALS[literal.lowercase(Locale.ROOT)]

    /**
     * Sets the language of [playerUuid] to [override] and returns the confirmation, already in
     * the new language; [audience] hears about it if the save cannot reach the microservice.
     */
    fun set(playerUuid: UUID, audience: Audience, override: LanguageOverride): Component {
        val key = SettingKeys.LANGUAGE_OVERRIDE
        val setting = SettingsService.getSettingByName(key.name)
            ?: return SurfTranslations.translate(playerUuid, SettingsCommandMessages.NOT_FOUND_KEY)

        SettingsCommandActions.setValue(playerUuid, audience, setting, key.serialize(override))

        return when (override.language) {
            null -> SurfTranslations.translate(playerUuid, "settings.command.language-auto")
            else -> SurfTranslations.translate(
                playerUuid, "settings.command.language-changed",
                "language" to SurfTranslations.translate(playerUuid, "settings.option.language-${override.language}"),
            )
        }
    }
}
