package dev.slne.surf.core.api.paper.command.argument

import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.CommandTree
import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CustomArgument
import dev.jorel.commandapi.arguments.StringArgument
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.paper.util.asPlayerViewer
import dev.slne.surf.core.api.player.SurfPlayer

/**
 * A player online anywhere in the network, resolved to their [SurfPlayer]. Suggests and accepts
 * only players the sender may see ([SurfCoreApi.canSee]); a vanished player the sender may not
 * see fails exactly like an offline or unknown one.
 */
class PlayerArgument(nodeName: String) :
    CustomArgument<SurfPlayer, String>(StringArgument(nodeName), { info ->
        SurfCoreApi.onlinePlayer(info.input)
            ?.takeIf { SurfCoreApi.canSee(info.sender.asPlayerViewer(), it) }
            ?: throw CustomArgumentException.fromAdventureComponent(
                buildText {
                    appendErrorPrefix()
                    error("Der Spieler wurde nicht gefunden.")
                })
    }) {
    init {
        replaceSuggestions(
            ArgumentSuggestions.stringCollection { info ->
                val input = info.currentArg.orEmpty()
                SurfCoreApi.onlinePlayers(info.sender.asPlayerViewer()).mapNotNull { player ->
                    player.name?.takeIf { it.startsWith(input, ignoreCase = true) }
                }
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
