package dev.slne.surf.core.paper.command

import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandAPICommand
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.core.core.client.command.AdminActionHelp
import dev.slne.surf.core.core.client.command.AdminCommandHelp
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.PaperFeature

/**
 * One action of a feature below `/surfcore <feature>`: `/surfcore <feature> <name> <arguments>`.
 *
 * [configure] adds the arguments and executors to the action's subcommand; the subcommand already
 * requires [permission]. [shortcutForms] are forms only the action's top-level command has
 * ([registerAdminShortcuts]): arguments on the root next to subcommands work there, unlike below
 * `/surfcore`.
 */
class PaperAdminAction(
    val name: String,
    val permission: String,
    val description: String,
    val arguments: String = "",
    val shortcutForms: List<CommandAPICommand.() -> Unit> = emptyList(),
    val configure: CommandAPICommand.() -> Unit,
) {
    val help get() = AdminActionHelp(name, arguments, description, permission)
}

/**
 * The single admin command of the Paper plugin, `/surfcore`. Each feature contributes its actions
 * through [PaperFeature.adminActions].
 */
object PaperAdminCommand {
    const val NAME = "surfcore"

    fun register(features: List<PaperFeature>) {
        val subtrees = features.flatMap { it.adminSubtrees().entries }
            .associate { it.key to it.value }
            .filterValues { it.isNotEmpty() }
        val help = subtrees.mapValues { (_, actions) -> actions.map { it.help } }

        commandAPICommand(NAME) {
            withPermission(CorePermissions.Admin.ROOT)

            anyExecutor { sender, _ ->
                sender.sendMessage(AdminCommandHelp.overview(NAME, help, sender.language(), sender::hasPermission))
            }

            for ((feature, actions) in subtrees) {
                subcommand(feature) {
                    withRequirement { sender -> actions.any { sender.hasPermission(it.permission) } }

                    anyExecutor { sender, _ ->
                        sender.sendMessage(
                            AdminCommandHelp.feature(
                                NAME, feature, help.getValue(feature), sender.language(), sender::hasPermission
                            )
                        )
                    }

                    for (action in actions) {
                        subcommand(action.name) {
                            withPermission(action.permission)
                            action.configure(this)
                        }
                    }
                }
            }
        }
    }
}
