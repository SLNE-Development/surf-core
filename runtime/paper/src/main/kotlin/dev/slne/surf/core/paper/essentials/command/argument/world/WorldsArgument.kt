package dev.slne.surf.core.paper.essentials.command.argument.world

import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CustomArgument
import dev.jorel.commandapi.arguments.StringArgument
import dev.slne.surf.core.paper.essentials.command.argument.translatedArgumentError
import org.bukkit.Bukkit
import org.bukkit.World
import org.bukkit.command.CommandSender

class WorldsArgument(nodeName: String) :
    CustomArgument<World, String>(StringArgument(nodeName), { info ->
        Bukkit.getWorld(info.input)
            ?: throw translatedArgumentError(info.sender, "essentials.argument.world-not-found")
    }) {
    init {
        this.replaceSuggestions(
            ArgumentSuggestions.stringCollection<CommandSender> {
                Bukkit.getWorlds().map { it.name }
            }
        )
    }
}
