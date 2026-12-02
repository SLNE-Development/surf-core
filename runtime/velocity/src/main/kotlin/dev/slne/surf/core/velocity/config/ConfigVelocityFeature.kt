package dev.slne.surf.core.velocity.config

import com.velocitypowered.api.command.CommandSource
import com.velocitypowered.api.proxy.Player
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.executors.CommandArguments
import dev.jorel.commandapi.kotlindsl.greedyStringArgument
import dev.jorel.commandapi.kotlindsl.stringArgument
import dev.slne.surf.core.core.client.command.CommandOutcome
import dev.slne.surf.core.core.client.config.ConfigCommands
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.velocity.VelocityFeature
import dev.slne.surf.core.velocity.command.VelocityAdminAction
import dev.slne.surf.core.velocity.command.anyExecutorSuspend
import dev.slne.surf.core.velocity.command.reply

/**
 * `/surfcorevelocity config get|set|reset|export|import`: the config store (plan §9).
 * Infrastructure, not switchable.
 */
object ConfigVelocityFeature : VelocityFeature {
    override val id = ConfigCommands.FEATURE
    override val switchable = false

    private fun action(
        name: String,
        permission: String,
        description: String,
        arguments: String,
        run: suspend (language: String, feature: String, arguments: String, author: String) -> CommandOutcome,
    ) = VelocityAdminAction(name, permission, description, "<feature> $arguments") {
        stringArgument("feature") {
            replaceSuggestions(ArgumentSuggestions.strings { ConfigCommands.features().toTypedArray() })
        }
        greedyStringArgument("arguments", optional = true)
        anyExecutorSuspend { sender, args -> sender.reply(run(sender.language(), args.feature, args.rest, sender.author)) }
    }

    private val CommandArguments.feature get() = get("feature") as String
    private val CommandArguments.rest get() = getOptional("arguments").orElse("") as String
    private val CommandSource.author get() = (this as? Player)?.username ?: "console"

    override fun adminActions() = listOf(
        action("get", ConfigCommands.GET, ConfigCommands.HELP_GET, "[path] [--server <s>|--category <c>]") { l, f, a, _ -> ConfigCommands.get(l, f, a) },
        action("set", ConfigCommands.SET, ConfigCommands.HELP_SET, "<path> <value> [--server <s>|--category <c>]", ConfigCommands::set),
        action("reset", ConfigCommands.RESET, ConfigCommands.HELP_RESET, "<path> [--server <s>|--category <c>]", ConfigCommands::reset),
        action("export", ConfigCommands.EXPORT, ConfigCommands.HELP_EXPORT, "[--server <s>|--category <c>]") { l, f, a, _ -> ConfigCommands.export(l, f, a) },
        action("import", ConfigCommands.IMPORT, ConfigCommands.HELP_IMPORT, "[--server <s>|--category <c>]", ConfigCommands::import),
    )
}
