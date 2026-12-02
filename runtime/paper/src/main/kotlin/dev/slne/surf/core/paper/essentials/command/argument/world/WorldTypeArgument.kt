package dev.slne.surf.core.paper.essentials.command.argument.world

import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CustomArgument
import dev.jorel.commandapi.arguments.StringArgument
import dev.slne.surf.core.paper.essentials.command.argument.translatedArgumentError

class WorldTypeArgument(nodeName: String) :
    CustomArgument<WorldTypeArgument.WorldType, String>(StringArgument(nodeName), { info ->
        WorldType.entries.firstOrNull { it.name == info.input.uppercase() }
            ?: throw translatedArgumentError(info.sender, "essentials.argument.world-type-not-found")
    }) {
    init {
        this.replaceSuggestions(
            ArgumentSuggestions.stringCollection {
                WorldType.entries.map {
                    it.name.lowercase()
                }
            }
        )
    }

    enum class WorldType {
        NORMAL,
        FLAT,
        LARGE_BIOMES,
        AMPLIFIED,
        VOID;

        fun vanilla(): org.bukkit.WorldType = when (this) {
            NORMAL -> org.bukkit.WorldType.NORMAL
            FLAT -> org.bukkit.WorldType.FLAT
            LARGE_BIOMES -> org.bukkit.WorldType.LARGE_BIOMES
            AMPLIFIED -> org.bukkit.WorldType.AMPLIFIED
            VOID -> org.bukkit.WorldType.NORMAL
        }
    }
}
