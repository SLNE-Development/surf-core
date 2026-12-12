package dev.slne.surf.core.paper.command

import dev.jorel.commandapi.kotlindsl.commandAPICommand
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.core.common.command.AdminShortcut
import dev.slne.surf.core.core.common.command.AdminShortcuts
import dev.slne.surf.core.paper.PaperFeature

private val log = logger()

/**
 * Registers every action of [subtrees] ([PaperFeature.adminSubtrees]) that has an [AdminShortcut]
 * as a top-level command: its label and aliases with the arguments of the long form and the
 * action's [PaperAdminAction.shortcutForms], needing only the action's own permission. Each form
 * is a registration of its own under the same label (Brigadier merges them), so a form must not
 * set a root permission: a stricter node belongs on its arguments.
 *
 * A shortcut that cannot be registered is logged and skipped, so one broken command does not stop
 * the others or the start of the feature.
 */
fun registerAdminShortcuts(subtrees: Map<String, List<PaperAdminAction>>) {
    for ((feature, actions) in subtrees) {
        for (action in actions) {
            val shortcut = AdminShortcuts.forAction(feature, action.name) ?: continue

            runCatching {
                for (form in listOf(action.configure) + action.shortcutForms) {
                    commandAPICommand(shortcut.label) {
                        if (shortcut.aliases.isNotEmpty()) withAliases(*shortcut.aliases.toTypedArray())
                        withPermission(action.permission)
                        form()
                    }
                }
            }.onFailure {
                log.atSevere().withCause(it).log("Could not register /%s (/surfcore %s %s)", shortcut.label, feature, action.name)
            }
        }
    }
}
