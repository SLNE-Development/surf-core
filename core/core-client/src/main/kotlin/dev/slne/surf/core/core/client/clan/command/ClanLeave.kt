package dev.slne.surf.core.core.client.clan.command

import dev.slne.surf.core.api.clan.SurfClanApi
import dev.slne.surf.core.api.clan.clan.Clan
import dev.slne.surf.core.api.clan.member.ClanMemberRole
import dev.slne.surf.core.core.client.clan.components.ClanComponents
import dev.slne.surf.core.core.client.clan.notify.ClanNotifications
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.clan.clan.ClanImpl
import java.util.*
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent

/**
 * Whether [player] holds the owner role in this clan; the owner cannot leave it, only delete it.
 */
fun Clan.isOwnedBy(player: UUID): Boolean = getMember(player)?.role == ClanMemberRole.OWNER

/**
 * Asks in [language] for confirmation before the clan is left, with [click] carrying out the leave.
 */
suspend fun leaveConfirmationMessage(clan: Clan, language: String, click: ClickEvent<*>): Component =
    SurfTranslations.translate(
        language, "clan.leave.question",
        "clan" to ClanComponents.renderClanInformationHover(clan as ClanImpl, language),
        "button" to SurfTranslations.translate(language, "clan.common.confirm-button")
            .hoverEvent(SurfTranslations.translate(language, "clan.leave.hover"))
            .clickEvent(click),
    )

/**
 * Removes [clicker] from the clan they confirmed leaving, provided they are still in that clan.
 */
suspend fun handleLeaveClick(
    clicked: Audience,
    clicker: UUID,
    clickerName: String,
    originalClanUuid: UUID
) {
    val clan = SurfClanApi.findClanByPlayer(clicker)
        ?: return clicked.sendTranslated("clan.common.no-longer-in-clan")

    if (clan.uuid != originalClanUuid) return clicked.sendTranslated("clan.leave.clan-changed")
    if (clan.isOwnedBy(clicker)) return clicked.sendTranslated("clan.leave.owner")
    if (!clan.removeMember(clicker)) return clicked.sendTranslated("clan.common.no-longer-in-clan")

    clicked.sendTranslated("clan.leave.left")
    ClanNotifications.broadcast(clan, "clan.leave.announcement", texts = mapOf("player" to clickerName))
}
