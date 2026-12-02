package dev.slne.surf.core.minestom.command

import dev.slne.surf.api.minestom.command.CommandAPICommand
import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.commandAPICommand
import dev.slne.surf.api.minestom.command.dsl.subcommand
import dev.slne.surf.api.minestom.permission.hasPermission
import dev.slne.surf.core.core.client.command.AdminActionHelp
import dev.slne.surf.core.core.client.command.AdminCommandHelp
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.MinestomFeature

/**
 * One action of a feature below `/surfcore <feature>`: `/surfcore <feature> <name> <arguments>`.
 *
 * [configure] adds the arguments and executors to the action's subcommand; the subcommand already
 * requires [permission].
 */
class MinestomAdminAction(
    val name: String,
    val permission: String,
    val description: String,
    val arguments: String = "",
    val configure: CommandAPICommand.() -> Unit,
) {
    val help get() = AdminActionHelp(name, arguments, description, permission)
}

/**
 * The single admin command of the Minestom plugin, `/surfcore`. Each feature contributes its
 * actions through [MinestomFeature.adminActions].
 */
object MinestomAdminCommand {
    const val NAME = "surfcore"

    fun register(features: List<MinestomFeature>) {
        val subtrees = features.flatMap { it.adminSubtrees().entries }
            .associate { it.key to it.value }
            .filterValues { it.isNotEmpty() }
        val help = subtrees.mapValues { (_, actions) -> actions.map { it.help } }

        commandAPICommand(NAME) {
            withPermission(CorePermissions.Admin.ROOT)

            anyExecutor { sender, _ ->
                sender.sendMessage(AdminCommandHelp.overview(NAME, help, sender.language()) { sender.hasPermission(it) })
            }

            for ((feature, actions) in subtrees) {
                withSubcommand(subcommand(feature) {
                    withRequirement { sender -> actions.any { sender.hasPermission(it.permission) } }

                    anyExecutor { sender, _ ->
                        sender.sendMessage(
                            AdminCommandHelp.feature(NAME, feature, help.getValue(feature), sender.language()) {
                                sender.hasPermission(it)
                            }
                        )
                    }

                    for (action in actions) {
                        withSubcommand(subcommand(action.name) {
                            withPermission(action.permission)
                            action.configure(this)
                        })
                    }
                })
            }
        }
    }
}
