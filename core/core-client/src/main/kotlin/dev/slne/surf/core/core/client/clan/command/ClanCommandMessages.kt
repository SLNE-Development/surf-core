package dev.slne.surf.core.core.client.clan.command

import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.api.clan.clan.Clan
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent

/**
 * The error in [language] shown when [input] is no hex color of [length] digits, with an example
 * of a valid one.
 */
fun invalidHexColorMessage(language: String, input: String, length: Int): Component {
    val example = if (length == CLAN_TAG_SHADOW_COLOR_LENGTH) "#FF6B6BCC" else "#FF6B6B"
    return SurfTranslations.translate(
        language, "clan.argument.invalid-color",
        "input" to input, "length" to length.toString(), "example" to example
    )
}

/**
 * The hex digits of [input] when it is a hex color of exactly [length] digits, written with or
 * without a leading number sign; `null` otherwise.
 */
fun normalizeHexColor(input: String, length: Int): String? {
    val digits = input.trim().removePrefix("#")
    return digits.takeIf { isHexColor(it, length) }
}

/** How many hex digits the foreground and background of a clan tag are written with. */
const val CLAN_TAG_COLOR_LENGTH = 6

/** How many hex digits the shadow of a clan tag is written with; it carries an alpha channel. */
const val CLAN_TAG_SHADOW_COLOR_LENGTH = 8

/**
 * Whether [input] is a hex color of exactly [length] digits, written without a leading number sign.
 */
fun isHexColor(input: String, length: Int): Boolean {
    if (input.length != length) return false

    for (char in input) {
        val isHexDigit = char in '0'..'9' || char in 'a'..'f' || char in 'A'..'F'
        if (!isHexDigit) return false
    }

    return true
}

/**
 * The hex colors offered for the foreground and background of a clan tag. They are written with a
 * number sign; input is accepted with or without one (see [normalizeHexColor]).
 */
val CLAN_TAG_COLOR_SUGGESTIONS = listOf(
    "#FF6B6B",
    "#4ECDC4",
    "#1A1A2E",
    "#F7B801",
    "#6A4C93",
    "#00C2FF",
    "#2EC4B6",
    "#E71D36"
)

/** The hex colors offered for the shadow of a clan tag, which carries an alpha channel. */
val CLAN_TAG_SHADOW_COLOR_SUGGESTIONS = listOf(
    "#FF6B6BCC",
    "#4ECDC480",
    "#1A1A2ECC",
    "#F7B80199",
    "#6A4C93B3",
    "#00C2FF66",
    "#2EC4B6AA",
    "#E71D3688"
)

/**
 * Tells [targetName]'s clan membership in [language], linking to the clan's information where
 * there is one.
 */
fun whoisMessage(language: String, targetName: String, clan: Clan?): Component {
    if (clan == null) return SurfTranslations.translate(language, "clan.whois.no-clan", "player" to targetName)

    val clanName = buildText {
        variableValue(clan.name)
        hoverEvent(SurfTranslations.translate(language, "clan.common.info-hover"))
        clickEvent(ClickEvent.runCommand("/clan info ${clan.tag}"))
    }

    return SurfTranslations.translate(language, "clan.whois.in-clan", "player" to targetName, "clan" to clanName)
}
