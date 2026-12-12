package dev.slne.surf.core.minestom.command

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.api.minestom.command.dsl.commandAPICommand
import dev.slne.surf.core.core.common.command.AdminShortcut
import dev.slne.surf.core.core.common.command.AdminShortcuts
import dev.slne.surf.core.minestom.MinestomFeature

private val log = logger()

/**
 * Registers every action of [subtrees] ([MinestomFeature.adminSubtrees]) that has an
 * [AdminShortcut] as a top-level command: its label and aliases with the arguments of the long
 * form and only the action's own permission. Actions in [skip] have a command tree of their own.
 * Linear commands cannot put an argument next to subcommands, so the old essentials forms
 * `/speed <speed>` and `/skin <name>` stay `/speed both <speed>` and `/skin set <name>` here.
 *
 * A shortcut that cannot be registered is logged and skipped, so one broken command does not stop
 * the others or the start of the feature.
 */
fun registerAdminShortcuts(subtrees: Map<String, List<MinestomAdminAction>>, skip: Set<String> = emptySet()) {
    for ((feature, actions) in subtrees) {
        for (action in actions) {
            if (action.name in skip) continue
            val shortcut = AdminShortcuts.forAction(feature, action.name) ?: continue

            runCatching {
                commandAPICommand(shortcut.label) {
                    if (shortcut.aliases.isNotEmpty()) withAliases(*shortcut.aliases.toTypedArray())
                    withPermission(action.permission)
                    action.configure(this)
                }
            }.onFailure {
                log.atSevere().withCause(it).log("Could not register /%s (/surfcore %s %s)", shortcut.label, feature, action.name)
            }
        }
    }
}
