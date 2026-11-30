package dev.slne.surf.core.core.client.command

import dev.slne.surf.api.core.font.toSmallCaps
import dev.slne.surf.api.core.messages.CommonComponents
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.i18n.Languages
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration

/**
 * What the help of the admin command shows about one action of a feature: `/<root> <feature>
 * <name> <arguments>` and its [description]. Only senders holding [permission] see it. The root
 * permission of the admin command is
 * [dev.slne.surf.core.core.common.permission.CorePermissions.Admin.ROOT].
 */
data class AdminActionHelp(
    val name: String,
    val arguments: String,
    val description: String,
    val permission: String,
) {
    fun usage(root: String, feature: String): String =
        listOf("/$root", feature, name, arguments).filter { it.isNotBlank() }.joinToString(" ")
}

/**
 * Renders the help of the admin command, the same on every platform.
 */
object AdminCommandHelp {

    /**
     * The overview `/<root>` shows: every feature the sender may administrate with the actions they
     * may run in it.
     */
    fun overview(
        root: String,
        features: Map<String, List<AdminActionHelp>>,
        language: String = Languages.FALLBACK,
        hasPermission: (String) -> Boolean,
    ): Component = buildText {
        appendInfoPrefix()
        primary(CommandHelp.helpText("common.admin.title", language, "Administration").toSmallCaps(), TextDecoration.BOLD)

        val visible = features.mapValues { (_, actions) -> actions.filter { hasPermission(it.permission) } }
            .filterValues { it.isNotEmpty() }

        if (visible.isEmpty()) {
            appendNewline()
            appendInfoPrefix()
            info(CommandHelp.helpText("common.command.nothing-available", language, CommandMessages.NOTHING_AVAILABLE))
            return@buildText
        }

        for ((feature, actions) in visible) {
            appendNewline()
            appendInfoPrefix()
            append(CommonComponents.EM_DASH)
            appendSpace()
            append {
                variableKey("/$root $feature")
                hoverEvent(buildText {
                    info(CommandHelp.helpText("common.admin.click-to-show", language, "Klicke, um die Aktionen anzuzeigen."))
                })
                clickRunsCommand("/$root $feature")
            }
            spacer(" - ")
            info(actions.joinToString(", ") { it.name })
        }
    }

    /**
     * The help `/<root> <feature>` shows: every action of [feature] the sender may run.
     */
    fun feature(
        root: String,
        feature: String,
        actions: List<AdminActionHelp>,
        language: String = Languages.FALLBACK,
        hasPermission: (String) -> Boolean,
    ): Component = CommandHelp.renderHelp(
        "/$root $feature",
        actions.filter { hasPermission(it.permission) }
            .map { HelpEntry(it.usage(root, feature), it.description, it.permission) },
        language,
    )
}
