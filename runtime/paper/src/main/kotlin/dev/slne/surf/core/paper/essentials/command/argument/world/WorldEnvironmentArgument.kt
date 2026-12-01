package dev.slne.surf.core.paper.essentials.command.argument.world

import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CustomArgument
import dev.jorel.commandapi.arguments.StringArgument
import dev.slne.surf.core.paper.essentials.command.argument.translatedArgumentError
import org.bukkit.World
import org.bukkit.command.CommandSender

class WorldEnvironmentArgument(nodeName: String) :
    CustomArgument<World.Environment, String>(StringArgument(nodeName), { info ->
        World.Environment.entries.firstOrNull { it.name == info.input.uppercase() }
            ?: throw translatedArgumentError(info.sender, "essentials.argument.world-environment-not-found")
    }) {
    init {
        this.replaceSuggestions(
            ArgumentSuggestions.stringCollection<CommandSender> {
                World.Environment.entries.map { it.name.lowercase() }
            }
        )
    }
}
