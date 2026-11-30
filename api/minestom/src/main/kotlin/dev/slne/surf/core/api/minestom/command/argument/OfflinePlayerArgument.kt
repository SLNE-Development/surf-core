package dev.slne.surf.core.api.minestom.command.argument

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

private const val SUGGESTION_LIMIT = 500

/**
 * Any known player, online or offline, resolved to their [SurfPlayer] (`null` when nobody of that
 * name is known) through [SurfCoreApi.player]. Suggests the online players the sender may see
 * first, then known names; a vanished player only appears among the known names, exactly like an
 * offline player.
 *
 * @param viewerOf how a command sender is judged, [asPlayerViewer] by default
 */
class OfflinePlayerArgument(
    nodeName: String,
    viewerOf: (CommandSender) -> PlayerViewer = CommandSender::asPlayerViewer,
) : CustomArgument<Deferred<SurfPlayer?>, String>(StringArgument(nodeName), { info ->
    val name = info.currentInput
    scope.async { SurfCoreApi.player(name) }
}) {

    init {
        replaceSuggestions(
            ArgumentSuggestions.stringCollection { info ->
                suggestions(viewerOf(info.sender), info.currentArg)
            }
        )
    }

    companion object {
        private val log = logger()
        private val scope = CoroutineScope(
            SupervisorJob() + Dispatchers.Default + CoroutineName("OfflinePlayerArgument") +
                    CoroutineExceptionHandler { _, throwable ->
                        log.atWarning()
                            .withCause(throwable)
                            .log("An error occurred in OfflinePlayerArgument")
                    }
        )

        private fun suggestions(viewer: PlayerViewer, input: String): List<String> {
            val suggestions = ArrayList<String>()
            val onlineNames = TreeSet(String.CASE_INSENSITIVE_ORDER)

            for (player in SurfCoreApi.onlinePlayers(viewer)) {
                if (suggestions.size >= SUGGESTION_LIMIT) break
                val name = player.name ?: continue
                if (!name.startsWith(input, ignoreCase = true)) continue

                suggestions += name
                onlineNames += name
            }

            val remaining = SUGGESTION_LIMIT - suggestions.size
            if (remaining > 0) {
                for (name in SurfCoreApi.knownPlayerNames(input, remaining + onlineNames.size)) {
                    if (suggestions.size >= SUGGESTION_LIMIT) break
                    if (name in onlineNames) continue

                    suggestions += name
                }
            }

            return suggestions
        }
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
