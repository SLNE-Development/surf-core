package dev.slne.surf.core.core.client.clan.command

import dev.slne.surf.core.core.client.clan.components.ClanComponents
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.common.clan.clan.ClanImpl
import net.kyori.adventure.text.Component

/**
 * Confirms to the inviter in [language] that [inviteeName] was invited into [clan].
 */
suspend fun inviteSentMessage(inviteeName: String, clan: ClanImpl, language: String): Component =
    SurfTranslations.translate(
        language, "clan.invite.sent",
        "player" to inviteeName,
        "clan" to ClanComponents.renderClanInformationHover(clan, language),
    )

/**
 * Confirms to the invitee in [language] that they joined [clan].
 */
suspend fun inviteAcceptedMessage(clan: ClanImpl, language: String): Component =
    SurfTranslations.translate(
        language, "clan.invite.accepted", "clan" to ClanComponents.renderClanInformationHover(clan, language)
    )
