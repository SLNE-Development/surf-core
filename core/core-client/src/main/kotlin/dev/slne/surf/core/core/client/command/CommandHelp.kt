package dev.slne.surf.core.core.client.command

import dev.slne.surf.api.core.font.toSmallCaps
import dev.slne.surf.api.core.messages.CommonComponents
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.i18n.Languages
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration

/**
 * One line of a command help: the full command line with its arguments ([usage], e.g.
 * `/friend add <spieler>`), a short [description] and the [permission] a sender needs to see the
 * line (`null`: every sender who may use the root command).
 *
 * The [description] (and the title of the help) is a translation key such as
 * `friends.help.add` when a text exists for it, otherwise it is shown as written (features not yet
 * converted, see `docs/translations.md`). A key used here must be a plain text without tags or
 * placeholders.
 */
data class HelpEntry(
    val usage: String,
    val description: String,
    val permission: String? = null,
)

/**
 * The styled help of a root command, shown when the root is run without arguments.
 *
 * Every platform renders the same help from the same entries; only the lines the sender has the
 * permission for are shown.
 */
class CommandHelp(
    val title: String,
    val entries: List<HelpEntry>,
) {
    /**
     * Renders the help for a sender who holds exactly the permissions [hasPermission] returns
     * `true` for.
     */
    fun render(language: String = Languages.FALLBACK, hasPermission: (String) -> Boolean): Component =
        renderHelp(title, entries.filter { entry -> entry.permission?.let(hasPermission) ?: true }, language)

    companion object {
        /**
         * Renders [entries] under [title] in [language]: one line per entry with the usage
         * (clicking it puts the command into the chat) and its description.
         */
        fun renderHelp(title: String, entries: List<HelpEntry>, language: String = Languages.FALLBACK): Component =
            buildText {
                appendInfoPrefix()
                primary(helpText(title, language).toSmallCaps(), TextDecoration.BOLD)

                if (entries.isEmpty()) {
                    appendNewline()
                    appendInfoPrefix()
                    info(helpText(NOTHING_AVAILABLE_KEY, language, CommandMessages.NOTHING_AVAILABLE))
                    return@buildText
                }

                for (entry in entries) {
                    appendNewline()
                    appendInfoPrefix()
                    append(CommonComponents.EM_DASH)
                    appendSpace()
                    append {
                        variableKey(entry.usage)
                        hoverEvent(buildText {
                            info(helpText(CLICK_TO_INSERT_KEY, language, "Klicke, um den Befehl einzufügen."))
                        })
                        clickSuggestsCommand(suggestionOf(entry.usage))
                    }
                    spacer(" - ")
                    info(helpText(entry.description, language))
                }
            }

        private const val NOTHING_AVAILABLE_KEY = "common.command.nothing-available"
        private const val CLICK_TO_INSERT_KEY = "common.help.click-to-insert"

        /**
         * The text of [textOrKey] in [language] if it is a translation key with a text, otherwise
         * [fallback] ([textOrKey] as written by default).
         */
        fun helpText(textOrKey: String, language: String, fallback: String = textOrKey): String {
            val bundle = SurfTranslations.bundle
            if (bundle.text(language, textOrKey) == null && bundle.text(Languages.FALLBACK, textOrKey) == null) {
                return fallback
            }
            return SurfTranslations.translator.raw(textOrKey, language)
        }

        /**
         * The part of [usage] in front of the first argument placeholder, which is what clicking a
         * help line puts into the chat.
         */
        fun suggestionOf(usage: String): String {
            val argumentStart = usage.indexOfFirst { it == '<' || it == '[' }
            if (argumentStart < 0) return usage

            return usage.substring(0, argumentStart)
        }
    }
}
