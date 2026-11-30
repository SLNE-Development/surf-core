package dev.slne.surf.core.api.minestom.command.argument

import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.minestom.command.CommandAPI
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
import net.minestom.server.command.CommandSender

/**
 * A player online anywhere in the network, resolved to their [SurfPlayer]. Suggests and accepts
 * only players the sender may see ([SurfCoreApi.canSee]); anybody else, vanished players included,
 * fails like an offline player.
 *
 * @param viewerOf how a command sender is judged, [asPlayerViewer] by default
 */
class PlayerArgument(
    nodeName: String,
    viewerOf: (CommandSender) -> PlayerViewer = CommandSender::asPlayerViewer,
) : CustomArgument<SurfPlayer, String>(StringArgument(nodeName), { info ->
    SurfCoreApi.onlinePlayer(info.currentInput)
        ?.takeIf { SurfCoreApi.canSee(viewerOf(info.sender), it) }
        ?: CommandAPI.failWithMessage(
            buildText {
                appendErrorPrefix()
                error("Der Spieler wurde nicht gefunden.")
            }
        )
}) {

    init {
        replaceSuggestions(
            ArgumentSuggestions.stringCollection { info ->
                val input = info.currentArg
                SurfCoreApi.onlinePlayers(viewerOf(info.sender))
                    .mapNotNull { player -> player.name?.takeIf { it.startsWith(input, ignoreCase = true) } }
            }
        )
    }
}

inline fun CommandTree.playerArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): CommandTree = then(
    PlayerArgument(nodeName).setOptional(optional).apply(block)
)

inline fun Argument<*>.playerArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): Argument<*> = then(
    PlayerArgument(nodeName).setOptional(optional).apply(block)
)

inline fun CommandAPICommand.playerArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): CommandAPICommand =
    withArguments(PlayerArgument(nodeName).setOptional(optional).apply(block))
