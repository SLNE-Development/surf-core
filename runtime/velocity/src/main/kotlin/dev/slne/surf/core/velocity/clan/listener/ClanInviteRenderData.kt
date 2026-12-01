package dev.slne.surf.core.velocity.clan.listener

import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.ComponentLike
import net.kyori.adventure.text.event.ClickEvent

/**
 * One pending clan invitation as listed to the invited player in [language], with buttons to
 * accept or deny it.
 */
internal data class ClanInviteRenderData(
    private val clanInformationHover: Component,
    private val clanTag: String,
    private val language: String,
) : ComponentLike {
    override fun asComponent(): Component = buildText {
        append(clanInformationHover)
        appendSpace()
        append(button("clan.invite.accept-button", "clan.invite.accept-hover", "/clan accept $clanTag"))
        appendSpace()
        append(button("clan.invite.deny-button", "clan.invite.deny-hover", "/clan deny $clanTag"))
    }

    private fun button(buttonKey: String, hoverKey: String, command: String) =
        SurfTranslations.translate(language, buttonKey)
            .hoverEvent(SurfTranslations.translate(language, hoverKey))
            .clickEvent(ClickEvent.runCommand(command))
}
