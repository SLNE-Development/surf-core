package dev.slne.surf.core.velocity.maintenance.command.argument

import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.context.CommandContext
import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.CommandTree
import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CommandAPIArgumentType
import dev.jorel.commandapi.executors.CommandArguments
import dev.slne.surf.core.core.client.essentials.logic.parseDuration
import java.time.Duration

/**
 * A maintenance countdown such as `30s`, `5m` or `1h`, parsed by the shared essentials
 * [parseDuration] (case-insensitive, overflow-safe). Unlike essentials, `infinite` is refused: a
 * countdown has to end.
 */
open class DurationArgument(nodeName: String) :
    Argument<Duration>(nodeName, StringArgumentType::string) {
    override fun getPrimitiveType(): Class<Duration> {
        return Duration::class.java
    }

    override fun getArgumentType(): CommandAPIArgumentType? {
        return CommandAPIArgumentType.PRIMITIVE_STRING
    }

    override fun <Source> parseArgument(
        cmdCtx: CommandContext<Source>,
        key: String,
        previousArgs: CommandArguments,
    ): Duration = parseDuration(StringArgumentType.getString(cmdCtx, key), allowInfinite = false)
        ?: throw argumentError(cmdCtx.source, "maintenance.argument.invalid-duration")

    init {
        replaceSuggestions(
            ArgumentSuggestions.stringCollection {
                listOf(
                    "30s",
                    "1m",
                    "1h"
                )
            }
        )
    }
}

inline fun CommandTree.durationArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): CommandTree = then(
    DurationArgument(nodeName).setOptional(optional).apply(block)
)

inline fun Argument<*>.durationArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): Argument<*> = then(
    DurationArgument(nodeName).setOptional(optional).apply(block)
)

inline fun CommandAPICommand.durationArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): CommandAPICommand =
    withArguments(DurationArgument(nodeName).setOptional(optional).apply(block))