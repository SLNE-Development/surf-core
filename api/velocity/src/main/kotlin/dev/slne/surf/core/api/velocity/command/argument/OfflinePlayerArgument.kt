package dev.slne.surf.core.api.velocity.command.argument

import dev.slne.surf.core.api.command.CommandArgumentLookups
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.context.CommandContext
import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.CommandTree
import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CommandAPIArgumentType
import dev.jorel.commandapi.executors.CommandArguments
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.velocity.util.asPlayerViewer
import kotlinx.coroutines.*
import kotlinx.coroutines.future.asDeferred
import kotlinx.coroutines.future.future
import java.util.*

/**
 * Any known player, online or not, resolved to their [SurfPlayer] via [SurfCoreApi.player]
 * (`null` when nobody knows the name). Suggests the online players the sender may see first, then
 * known player names; a vanished player the sender may not see only appears among the known names,
 * exactly like an offline player.
 *
 * The value is a lookup that starts when the command awaits it ([CommandArgumentLookups.lookupOfflinePlayer]):
 * `args.get<Deferred<SurfPlayer?>>("target").await()` in a suspending executor. A failing lookup
 * is thrown by `await()`; a command that never awaits causes no lookup.
 */
@Suppress("UNCHECKED_CAST")
open class OfflinePlayerArgument(nodeName: String) :
    Argument<Deferred<SurfPlayer?>>(nodeName, StringArgumentType::string) {
    override fun getPrimitiveType(): Class<Deferred<SurfPlayer?>> {
        return Deferred::class.java as Class<Deferred<SurfPlayer?>>
    }

    override fun getArgumentType(): CommandAPIArgumentType? {
        return CommandAPIArgumentType.PRIMITIVE_STRING
    }

    override fun <Source> parseArgument(
        cmdCtx: CommandContext<Source>,
        key: String,
        previousArgs: CommandArguments,
    ): Deferred<SurfPlayer?> {
        return CommandArgumentLookups.lookupOfflinePlayer(StringArgumentType.getString(cmdCtx, key))
    }

    init {
        replaceSuggestions(
            ArgumentSuggestions.stringCollection { info ->
                CommandArgumentLookups.offlinePlayerSuggestions(info.sender.asPlayerViewer(), info.currentArg.orEmpty())
            }
        )
    }
}

inline fun CommandTree.offlinePlayerArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): CommandTree = then(
    OfflinePlayerArgument(nodeName).setOptional(optional).apply(block)
)

inline fun Argument<*>.offlinePlayerArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): Argument<*> = then(
    OfflinePlayerArgument(nodeName).setOptional(optional).apply(block)
)

inline fun CommandAPICommand.offlinePlayerArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): CommandAPICommand =
    withArguments(OfflinePlayerArgument(nodeName).setOptional(optional).apply(block))
