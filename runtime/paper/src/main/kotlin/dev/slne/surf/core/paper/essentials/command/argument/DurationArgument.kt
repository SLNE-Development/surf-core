package dev.slne.surf.core.paper.essentials.command.argument

import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CustomArgument
import dev.jorel.commandapi.arguments.StringArgument
import java.time.Duration
import org.bukkit.command.CommandSender

/**
 * A real-time duration such as `30s`, `5m`, `2h`, `1d`, `1w` or `infinite` (see [INFINITE_DURATION]).
 * Vanilla commands use `minecraft:time` (ticks) instead; this one is for essentials' own commands.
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

/**
 * What `infinite` parses to. Negative, so it never passes a "at least n seconds" check, and small
 * enough that converting it to millis or ticks cannot overflow (the old
 * `Duration.ofMillis(Long.MAX_VALUE).negated()` turned into garbage tick values).
 */
val INFINITE_DURATION: Duration = Duration.ofSeconds(-1)

private val regex = Regex("^(?:(\\d+)([smhdw])|infinite)$")

/** Parses `<n>s|m|h|d|w` or `infinite`; `null` for anything else or values that overflow. */
fun parseDuration(input: String): Duration? {
    val match = regex.matchEntire(input.trim()) ?: return null

    if (match.value == "infinite") {
        return INFINITE_DURATION
    }

    val (valueStr, unit) = match.destructured
    val value = valueStr.toLongOrNull() ?: return null
    val secondsPerUnit = when (unit) {
        "s" -> 1L
        "m" -> 60L
        "h" -> 3_600L
        "d" -> 86_400L
        "w" -> 604_800L
        else -> return null
    }

    return try {
        Duration.ofSeconds(Math.multiplyExact(value, secondsPerUnit)).also { it.toMillis() }
    } catch (_: ArithmeticException) {
        null
    }
}
