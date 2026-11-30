package dev.slne.surf.core.api.velocity.command.argument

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

private const val SUGGESTION_LIMIT = 500

/**
 * Any known player, online or not, resolved to their [SurfPlayer] via [SurfCoreApi.player]
 * (`null` when nobody knows the name). Suggests the online players the sender may see first, then
 * known player names; a vanished player the sender may not see only appears among the known names,
 * exactly like an offline player.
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
        val name = StringArgumentType.getString(cmdCtx, key)
        return scope.future { SurfCoreApi.player(name) }.asDeferred()
    }

    init {
        replaceSuggestions(
            ArgumentSuggestions.stringCollection { info ->
                val input = info.currentArg.orEmpty()
                val suggestions = ArrayList<String>()
                val onlineNames = TreeSet(String.CASE_INSENSITIVE_ORDER)

                for (player in SurfCoreApi.onlinePlayers(info.sender.asPlayerViewer())) {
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

                suggestions
            }
        )
    }

    companion object {
        private val log = logger()
        private val scope =
            CoroutineScope(Dispatchers.IO + SupervisorJob() + CoroutineName("OfflinePlayerArgument") + CoroutineExceptionHandler { _, throwable ->
                log.atWarning()
                    .withCause(throwable)
                    .log("An error occurred in OfflinePlayerArgument")
            })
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
