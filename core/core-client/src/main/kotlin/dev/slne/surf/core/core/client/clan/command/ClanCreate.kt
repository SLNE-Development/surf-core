package dev.slne.surf.core.core.client.clan.command

import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.api.clan.clan.ClanCreationResult
import dev.slne.surf.core.api.clan.clan.ClanValidationResult
import dev.slne.surf.core.core.client.clan.components.ClanComponents
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.common.clan.clan.ClanImpl
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration

/**
 * Reports in [language] that the clan was created, with its information available on hover.
 */
suspend fun clanCreatedMessage(clan: ClanImpl, language: String) = SurfTranslations.translate(
    language, "clan.create.success", "clan" to ClanComponents.renderClanInformationHover(clan, language)
)

/**
 * Reports in [language] why creating a clan was rejected.
 */
fun clanCreationFailedMessage(result: ClanCreationResult, language: String): Component = when (result) {
    is ClanCreationResult.InvalidTagOrName -> clanValidationMessage(result.reason, language)
    ClanCreationResult.OwnerIsAlreadyInClan -> SurfTranslations.translate(language, "clan.common.already-in-clan")
    ClanCreationResult.ClanNameAlreadyExists -> SurfTranslations.translate(language, "clan.create.name-exists")
    ClanCreationResult.ClanTagAlreadyExists -> SurfTranslations.translate(language, "clan.create.tag-exists")
    ClanCreationResult.ClanAlreadyExists -> SurfTranslations.translate(language, "clan.create.exists")
    is ClanCreationResult.Success -> Component.empty()
}

private fun clanValidationMessage(result: ClanValidationResult, language: String): Component = when (result) {
    is ClanValidationResult.NameOutOfRange ->
        SurfTranslations.translate(language, "clan.create.name-length", "min" to result.min, "max" to result.max)

    is ClanValidationResult.TagOutOfRange ->
        SurfTranslations.translate(language, "clan.create.tag-length", "min" to result.min, "max" to result.max)

    is ClanValidationResult.InvalidTagCharacters ->
        SurfTranslations.translate(language, "clan.create.invalid-tag-characters", "characters" to markInvalidCharacters(result))

    ClanValidationResult.TagViolation -> SurfTranslations.translate(language, "clan.create.tag-not-allowed")
    ClanValidationResult.Valid -> Component.empty()
}

/** The typed tag with every invalid character underlined in the error colour. */
private fun markInvalidCharacters(result: ClanValidationResult.InvalidTagCharacters) = buildText {
    for (entry in result.characters.char2BooleanEntrySet()) {
        val char = entry.charKey

        if (entry.booleanValue) {
            text(char, Colors.GRAY)
        } else {
            append {
                text(char, Colors.ERROR)
                decorate(TextDecoration.UNDERLINED)
            }
        }
    }
}
