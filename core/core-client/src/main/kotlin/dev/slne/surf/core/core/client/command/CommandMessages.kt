package dev.slne.surf.core.core.client.command

import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.i18n.Languages
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.format.TextDecoration

/**
 * The texts every command uses for the same situation, so that "unknown player", "player not
 * online", missing permissions and so on read the same in every feature and on every platform.
 *
 * The `*_KEY` constants are the translation keys (`common.command.*`, docs/translations.md); render
 * them for the receiver (`sender.translate(CommandMessages.PLAYER_NOT_FOUND_KEY)`). Every one of
 * them except [NOTHING_AVAILABLE_KEY] is a complete error message with its prefix.
 */
object CommandMessages {
    const val PLAYER_NOT_FOUND_KEY = "common.command.player-not-found"
    const val PLAYER_NOT_ONLINE_KEY = "common.command.player-not-online"
    const val NO_PERMISSION_KEY = "common.command.no-permission"
    const val PLAYERS_ONLY_KEY = "common.command.players-only"
    const val NOT_YOURSELF_KEY = "common.command.not-yourself"
    const val CONFIRMATION_EXPIRED_KEY = "common.command.confirmation-expired"
    const val SERVICE_UNAVAILABLE_KEY = "common.command.service-unavailable"

    /** A plain text without prefix (used inside the help). */
    const val NOTHING_AVAILABLE_KEY = "common.command.nothing-available"

    /*
     * The German texts of the keys above, for features whose texts are not converted yet. Converted
     * code uses the keys.
     */
    const val PLAYER_NOT_FOUND = "Der Spieler wurde nicht gefunden."
    const val PLAYER_NOT_ONLINE = "Der Spieler ist nicht online."
    const val NO_PERMISSION = "Dazu hast du keine Berechtigung."
    const val PLAYERS_ONLY = "Diesen Befehl können nur Spieler ausführen."
    const val NOT_YOURSELF = "Das kannst du nicht mit dir selbst tun."
    const val NOTHING_AVAILABLE = "Hier gibt es für dich nichts zu tun."
    const val CONFIRMATION_EXPIRED = "Die Bestätigung ist abgelaufen. Bitte führe den Befehl erneut aus."
    const val SERVICE_UNAVAILABLE = "Der Dienst ist gerade nicht erreichbar. Bitte versuche es später erneut."

    /**
     * Reports that the configuration of [feature] was read again, which took [millis], in
     * [language] (`common.command.config-reloaded`).
     */
    fun configReloaded(feature: String, millis: Long, language: String = Languages.FALLBACK): Component =
        SurfTranslations.translate(
            language, "common.command.config-reloaded",
            "feature" to feature, "millis" to "${millis}ms",
        )

    /**
     * Reports in [language] that reading the configuration of [feature] failed, optionally with
     * the [reason]; the old configuration stays active.
     */
    fun configReloadFailed(feature: String, reason: String? = null, language: String = Languages.FALLBACK): Component =
        if (reason == null) {
            SurfTranslations.translate(language, "common.config.reload-failed", "feature" to feature)
        } else {
            SurfTranslations.translate(
                language, "common.config.reload-failed-reason", "feature" to feature, "reason" to reason
            )
        }

    /**
     * Asks the sender to confirm a destructive action: [question] is followed by a button that
     * runs [click]; [warning] is shown when hovering the button. German only; converted features
     * use `translatedConfirmation`.
     */
    fun confirmation(question: Component, warning: String, click: ClickEvent<*>): Component = buildText {
        appendWarningPrefix()
        append(question)
        appendSpace()
        append {
            error("[Bestätigen]", TextDecoration.BOLD)
            hoverEvent(buildText {
                error("Achtung: ", TextDecoration.BOLD)
                error(warning)
                appendNewline(2)
                info("Klicke, um zu bestätigen.")
            })
            clickEvent(click)
        }
    }
}
