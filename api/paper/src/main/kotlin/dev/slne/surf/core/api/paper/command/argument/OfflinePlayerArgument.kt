package dev.slne.surf.core.api.paper.command.argument

import dev.slne.surf.core.api.command.CommandArgumentLookups
import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.CommandTree
import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CustomArgument
import dev.jorel.commandapi.arguments.StringArgument
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.paper.util.asPlayerViewer
import dev.slne.surf.core.api.player.SurfPlayer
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
class OfflinePlayerArgument(nodeName: String) :
    CustomArgument<Deferred<SurfPlayer?>, String>(StringArgument(nodeName), { info ->
        CommandArgumentLookups.lookupOfflinePlayer(info.input)
    }) {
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
