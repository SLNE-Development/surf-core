package dev.slne.surf.core.core.client.clan.components

import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.CommonComponents
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.api.clan.clan.Clan.Companion.DISCORD_LINK_REQUIRED_MEMBERS
import dev.slne.surf.core.api.clan.member.ClanMemberRole
import dev.slne.surf.core.core.client.clan.command.normalizeDiscordInvite
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.formatDateTime
import dev.slne.surf.core.core.client.util.usernameOrUuid
import dev.slne.surf.core.core.common.clan.clan.ClanImpl
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent

/**
 * The components that describe a clan, shared by every platform, rendered in the receiver's
 * language.
 */
object ClanComponents {

    /**
     * The clan's name; hovering shows its information, clicking (with [withInvite]) opens its
     * Discord.
     */
    suspend fun renderClanInformationHover(
        clan: ClanImpl,
        language: String,
        withInvite: Boolean = true,
    ) = buildText {
        val hoverComponent = buildText {
            append(renderClanInformation(clan, language))

            if (withInvite) {
                appendNewline()
                appendNewline()
                append(SurfTranslations.translate(language, "clan.info.discord-hover"))
            }
        }

        variableValue(clan.name)
        hoverEvent(hoverComponent)

        if (withInvite) {
            clickEvent(discordClickEvent(clan))
        }
    }

    suspend fun renderClanInformation(clan: ClanImpl, language: String): Component = buildText {
        val activeMemberCount = clan.activeMemberCount

        append(
            SurfTranslations.translate(
                language, "clan.info.details",
                "name" to clan.name,
                "tag" to clan.tag,
                "leaders" to clan.members.count { it.role == ClanMemberRole.LEADER || it.role == ClanMemberRole.OWNER },
                "officers" to clan.members.count { it.role == ClanMemberRole.OFFICER },
                "active" to activeMemberCount,
                "total" to clan.members.size,
                "creator" to usernameOrUuid(clan.createdByUuid),
                "created" to clan.createdAt.formatDateTime(language),
            )
        )

        if (activeMemberCount >= DISCORD_LINK_REQUIRED_MEMBERS) {
            appendNewline()
            append(
                SurfTranslations.translate(
                    language, "clan.info.discord-line",
                    "discord" to (clan.discordInvite?.let { Component.text(it, Colors.WHITE) }
                        ?: CommonComponents.DISCORD_LINK.color(Colors.WHITE)),
                ).clickEvent(discordClickEvent(clan))
            )
        }
    }

    /** Opens the clan's own Discord invite, or the network's Discord where it has none. */
    private fun discordClickEvent(clan: ClanImpl) =
        clan.discordInvite?.let { ClickEvent.openUrl(normalizeDiscordInvite(it)) } ?: CommonComponents.DISCORD_LINK.clickEvent()
}

/** The name of this role in [language], in the role's colour. */
fun ClanMemberRole.render(language: String): Component =
    SurfTranslations.translate(language, "clan.role.${name.lowercase()}").colorIfAbsent(displayName.color())
