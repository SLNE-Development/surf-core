package dev.slne.surf.core.paper.essentials.command.argument

import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CustomArgument
import dev.jorel.commandapi.arguments.StringArgument
import dev.slne.surf.core.core.client.essentials.logic.INFINITE_DURATION
import dev.slne.surf.core.core.client.essentials.logic.parseDuration
import java.time.Duration
import org.bukkit.command.CommandSender

/**
 * A real-time duration such as `30s`, `5m`, `2h`, `1d`, `1w` or `infinite` (see [INFINITE_DURATION]).
 * Vanilla commands use `minecraft:time` (ticks) instead; this one is for essentials' own commands.
 * Parsed by the shared [parseDuration], like the Minestom argument.
 */
class DurationArgument(nodeName: String) :
    CustomArgument<Duration, String>(StringArgument(nodeName), { info ->
        parseDuration(info.input) ?: throw translatedArgumentError(info.sender, "essentials.argument.invalid-duration")
    }) {
    init {
        this.replaceSuggestions(
            ArgumentSuggestions.stringCollection<CommandSender> {
                listOf(
                    "10s",
                    "30s",
                    "1m",
                    "5m",
                    "10m",
                    "30m",
                    "1h",
                    "2h",
                    "6h",
                    "12h",
                    "1d",
                    "2d",
                    "3d",
                    "1w",
                    "infinite"
                )
            }
        )
    }
}
