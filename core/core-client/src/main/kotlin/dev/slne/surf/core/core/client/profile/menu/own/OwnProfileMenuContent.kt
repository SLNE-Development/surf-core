package dev.slne.surf.core.core.client.profile.menu.own

import dev.slne.surf.api.core.font.toSmallCaps
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.builder.SurfComponentBuilder
import dev.slne.surf.api.core.minimessage.miniMessage
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.formatDateTime
import dev.slne.surf.core.core.client.playtime.command.formatSeconds
import dev.slne.surf.core.core.client.playtime.service.PlaytimeService
import dev.slne.surf.core.core.client.util.luckPermsPrefix
import dev.slne.surf.core.core.common.player.PlayerSessionService
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.Component.empty
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration

/**
 * Applies the profile menu's accent color to [text].
 */
fun SurfComponentBuilder.localColored(text: Any, vararg decoration: TextDecoration) =
    text(text.toString(), TextColor.color(0x42f590), *decoration)

/**
 * The platform-independent texts (`i18n/profile`, `profile.own.*`) of the own-profile menu, each
 * in the language of the viewer.
 *
 * Platform modules supply the inventory items and the click handling and take their display
 * names and lore from here, so both platforms render the same menu.
 */
object OwnProfileMenuContent {

    /** The title of the menu in [language]; the view's constructor string is the German fallback. */
    fun title(language: String): Component = SurfTranslations.translate(language, "profile.own.title")

    private fun text(language: String, key: String): Component = SurfTranslations.translate(language, key)

    private fun unknown(language: String) = SurfTranslations.translator.raw("profile.own.unknown", language)

    /**
     * The display name of the head item belonging to the player named [playerName].
     */
    fun headDisplayName(playerName: String): Component = buildText {
        localColored(playerName.toSmallCaps(), TextDecoration.BOLD)
    }

    /**
     * The lore of the head item, describing [surfPlayer]'s rank, session, server and first login.
     */
    fun headLore(surfPlayer: SurfPlayer, language: String): Array<Component> = arrayOf(
        empty(),
        text(language, "profile.own.rank"),
        buildText { append(miniMessage.deserialize(luckPermsPrefix(surfPlayer.uuid).ifEmpty { "/" })) },

        empty(),
        text(language, "profile.own.session"),
        buildText {
            note(
                PlaytimeService.currentSession(surfPlayer.uuid)
                    ?.durationSeconds
                    ?.formatSeconds() ?: "0s"
            )
        },

        empty(),
        text(language, "profile.own.server"),
        buildText { note(surfPlayer.currentServer?.name ?: unknown(language)) },

        empty(),
        text(language, "profile.own.first-login"),
        // The player is online (it is their own profile), so their session knows the first login.
        buildText {
            note(PlayerSessionService.find(surfPlayer.uuid)?.firstSeen?.formatDateTime(language) ?: unknown(language))
        },
    )

    fun friendsDisplayName(language: String): Component = buildText {
        localColored(SurfTranslations.translator.raw("profile.own.friends", language).toSmallCaps(), TextDecoration.BOLD)
    }

    fun friendsLore(language: String): Array<Component> = arrayOf(
        empty(),
        text(language, "profile.own.description"),
        text(language, "profile.own.friends-line-1"),
        text(language, "profile.own.friends-line-2"),

        empty(),
        text(language, "profile.own.friends-click"),
    )

    fun settingsDisplayName(language: String): Component = buildText {
        localColored(SurfTranslations.translator.raw("profile.own.settings", language).toSmallCaps(), TextDecoration.BOLD)
    }

    fun settingsLore(language: String): Array<Component> = arrayOf(
        empty(),
        text(language, "profile.own.description"),
        text(language, "profile.own.settings-line-1"),
        text(language, "profile.own.settings-line-2"),
        text(language, "profile.own.settings-line-3"),
        text(language, "profile.own.settings-line-4"),

        empty(),
        text(language, "profile.own.settings-click"),
    )
}
