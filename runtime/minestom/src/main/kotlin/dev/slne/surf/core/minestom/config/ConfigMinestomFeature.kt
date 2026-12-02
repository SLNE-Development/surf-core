package dev.slne.surf.core.minestom.config

import dev.slne.surf.api.minestom.command.dsl.greedyStringArgument
import dev.slne.surf.api.minestom.command.dsl.stringArgument
import dev.slne.surf.api.minestom.command.executor.CommandArguments
import dev.slne.surf.api.minestom.command.suggestion.ArgumentSuggestions
import dev.slne.surf.core.core.client.command.CommandOutcome
import dev.slne.surf.core.core.client.config.ConfigCommands
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.minestom.MinestomFeature
import dev.slne.surf.core.minestom.command.MinestomAdminAction
import dev.slne.surf.core.minestom.command.anyExecutorSuspend
import dev.slne.surf.core.minestom.command.reply
import net.minestom.server.command.CommandSender
import net.minestom.server.entity.Player

/**
 * `/surfcore config get|set|reset|export|import`: the config store (plan §9). Infrastructure,
 * not switchable.
 */
object ConfigMinestomFeature : MinestomFeature {
    override val id = ConfigCommands.FEATURE
    override val switchable = false

    private fun action(
        name: String,
        permission: String,
        description: String,
        arguments: String,
        run: suspend (language: String, feature: String, arguments: String, author: String) -> CommandOutcome,
    ) = MinestomAdminAction(name, permission, description, "<feature> $arguments") {
        stringArgument("feature") {
            replaceSuggestions(ArgumentSuggestions.strings { ConfigCommands.features() })
        }
        greedyStringArgument("arguments", optional = true)
        anyExecutorSuspend { sender, args -> sender.reply(run(sender.language(), args.feature, args.rest, sender.author)) }
    }

    private val CommandArguments.feature: String get() = get("feature")
    private val CommandArguments.rest: String get() = getOptional<String>("arguments") ?: ""
    private val CommandSender.author get() = (this as? Player)?.username ?: "console"

    override fun adminActions() = listOf(
        action("get", ConfigCommands.GET, ConfigCommands.HELP_GET, "[path] [--server <s>|--category <c>]") { l, f, a, _ -> ConfigCommands.get(l, f, a) },
        action("set", ConfigCommands.SET, ConfigCommands.HELP_SET, "<path> <value> [--server <s>|--category <c>]", ConfigCommands::set),
        action("reset", ConfigCommands.RESET, ConfigCommands.HELP_RESET, "<path> [--server <s>|--category <c>]", ConfigCommands::reset),
        action("export", ConfigCommands.EXPORT, ConfigCommands.HELP_EXPORT, "[--server <s>|--category <c>]") { l, f, a, _ -> ConfigCommands.export(l, f, a) },
        action("import", ConfigCommands.IMPORT, ConfigCommands.HELP_IMPORT, "[--server <s>|--category <c>]", ConfigCommands::import),
    )
}
