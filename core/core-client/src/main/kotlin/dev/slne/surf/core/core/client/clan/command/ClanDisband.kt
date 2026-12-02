package dev.slne.surf.core.core.client.clan.command

import dev.slne.surf.core.api.clan.SurfClanApi
import dev.slne.surf.core.api.clan.clan.Clan
import dev.slne.surf.core.api.clan.permission.ClanPermission
import dev.slne.surf.core.core.client.clan.components.ClanComponents
import dev.slne.surf.core.core.client.clan.notify.ClanNotifications
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.clan.clan.ClanImpl
import java.util.*
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent

const val CLAN_MAX_MEMBERS_DISBAND = 50

/**
 * Why a clan may not be disbanded by a specific member; [key] is the error's translation key.
 */
enum class DisbandError(val key: String) {
    NO_PERMISSION("clan.delete.no-permission"),
    TOO_MANY_MEMBERS("clan.delete.too-many-members");

    /** The error in [language]. */
    fun message(language: String): Component =
        SurfTranslations.translate(language, key, "max" to CLAN_MAX_MEMBERS_DISBAND.toString())
}

/**
 * The reason [playerUuid] may not disband this clan, or `null` when they may.
 */
fun Clan.canBeDisbandedBy(playerUuid: UUID): DisbandError? {
    if (!hasMemberPermission(playerUuid, ClanPermission.DISBAND)) {
        return DisbandError.NO_PERMISSION
    }
    if (members.size > CLAN_MAX_MEMBERS_DISBAND) {
        return DisbandError.TOO_MANY_MEMBERS
    }
    return null
}

/**
 * Asks in [language] for confirmation before the clan is disbanded, with [click] carrying out the
 * disband.
 */
suspend fun disbandConfirmationMessage(clan: Clan, language: String, click: ClickEvent<*>): Component =
    SurfTranslations.translate(
        language, "clan.delete.question",
        "clan" to ClanComponents.renderClanInformationHover(clan as ClanImpl, language),
        "button" to SurfTranslations.translate(language, "clan.common.confirm-button")
            .hoverEvent(SurfTranslations.translate(language, "clan.delete.hover"))
            .clickEvent(click),
    )

/**
 * Disbands the clan [clicker] confirmed, provided they are still in it and still allowed to.
 */
suspend fun handleDisbandClick(clicked: Audience, clicker: UUID, oldClanUuid: UUID) {
    val currentClan = SurfClanApi.findClanByPlayer(clicker)
    if (currentClan?.uuid != oldClanUuid) return clicked.sendTranslated("clan.delete.no-longer-in-clan")

    currentClan.canBeDisbandedBy(clicker)?.let { error ->
        return clicked.sendMessage(error.message(clicked.language()))
    }

    if (!currentClan.delete()) return clicked.sendTranslated("clan.delete.failed")

    ClanNotifications.send(
        currentClan.members.map { it.uuid }, "clan.delete.announcement", texts = mapOf("clan" to currentClan.name)
    )
}
