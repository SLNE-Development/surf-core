package dev.slne.surf.core.api.minestom.command.argument

import dev.slne.surf.core.api.command.CommandArgumentLookups
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.api.minestom.command.CommandAPICommand
import dev.slne.surf.api.minestom.command.CommandTree
import dev.slne.surf.api.minestom.command.argument.Argument
import dev.slne.surf.api.minestom.command.argument.CustomArgument
import dev.slne.surf.api.minestom.command.argument.StringArgument
import dev.slne.surf.api.minestom.command.suggestion.ArgumentSuggestions
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.minestom.util.asPlayerViewer
import dev.slne.surf.core.api.player.PlayerViewer
import dev.slne.surf.core.api.player.SurfPlayer
import java.util.*
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import net.minestom.server.command.CommandSender

/**
 * Any known player, online or offline, resolved to their [SurfPlayer] (`null` when nobody of that
 * name is known) through [SurfCoreApi.player]. Suggests the online players the sender may see
 * first, then known names; a vanished player only appears among the known names, exactly like an
 * offline player.
 *
 * The value is a running lookup ([CommandArgumentLookups.lookupOfflinePlayer]):
 * `args.get<Deferred<SurfPlayer?>>("target").await()` in a suspending executor. A failing lookup
 * is thrown by `await()` and is lost if the command never awaits it.
 *
 * @param viewerOf how a command sender is judged, [asPlayerViewer] by default
 */
public class OfflinePlayerArgument(
    nodeName: String,
    viewerOf: (CommandSender) -> PlayerViewer = CommandSender::asPlayerViewer,
) : CustomArgument<Deferred<SurfPlayer?>, String>(StringArgument(nodeName), { info ->
    CommandArgumentLookups.lookupOfflinePlayer(info.currentInput)
}) {

    init {
        replaceSuggestions(
            ArgumentSuggestions.stringCollection { info ->
                CommandArgumentLookups.offlinePlayerSuggestions(viewerOf(info.sender), info.currentArg)
            }
        )
    }
}

public inline fun CommandTree.offlinePlayerArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): CommandTree = then(
    OfflinePlayerArgument(nodeName).setOptional(optional).apply(block)
)

public inline fun Argument<*>.offlinePlayerArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): Argument<*> = then(
    OfflinePlayerArgument(nodeName).setOptional(optional).apply(block)
)

public inline fun CommandAPICommand.offlinePlayerArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): CommandAPICommand =
    withArguments(OfflinePlayerArgument(nodeName).setOptional(optional).apply(block))
