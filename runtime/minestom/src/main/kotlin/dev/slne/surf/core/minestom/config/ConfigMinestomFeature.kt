package dev.slne.surf.core.minestom.config

import dev.slne.surf.api.minestom.command.dsl.greedyStringArgument
import dev.slne.surf.api.minestom.command.dsl.stringArgument
import dev.slne.surf.api.minestom.command.executor.CommandArguments
import dev.slne.surf.api.minestom.command.suggestion.ArgumentSuggestions
import dev.slne.surf.core.core.client.command.CommandOutcome
import dev.slne.surf.core.core.client.config.ConfigCommands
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
        run: suspend (feature: String, arguments: String, author: String) -> CommandOutcome,
    ) = MinestomAdminAction(name, permission, description, "<feature> $arguments") {
        stringArgument("feature") {
            replaceSuggestions(ArgumentSuggestions.strings { ConfigCommands.features() })
        }
        greedyStringArgument("arguments", optional = true)
        anyExecutorSuspend { sender, args -> sender.reply(run(args.feature, args.rest, sender.author)) }
    }

    private val CommandArguments.feature: String get() = get("feature")
    private val CommandArguments.rest: String get() = getOptional<String>("arguments") ?: ""
    private val CommandSender.author get() = (this as? Player)?.username ?: "console"

    override fun adminActions() = listOf(
        action("get", ConfigCommands.GET, "Zeigt einen Konfigurationswert und seine Einträge", "[pfad] [--server <s>|--category <c>]") { f, a, _ -> ConfigCommands.get(f, a) },
        action("set", ConfigCommands.SET, "Setzt einen Konfigurationswert (JSON oder Text)", "<pfad> <wert> [--server <s>|--category <c>]", ConfigCommands::set),
        action("reset", ConfigCommands.RESET, "Setzt einen Konfigurationswert zurück", "<pfad> [--server <s>|--category <c>]", ConfigCommands::reset),
        action("export", ConfigCommands.EXPORT, "Exportiert die Konfiguration als YAML-Datei", "[--server <s>|--category <c>]") { f, a, _ -> ConfigCommands.export(f, a) },
        action("import", ConfigCommands.IMPORT, "Importiert die exportierte YAML-Datei", "[--server <s>|--category <c>]", ConfigCommands::import),
    )
}
