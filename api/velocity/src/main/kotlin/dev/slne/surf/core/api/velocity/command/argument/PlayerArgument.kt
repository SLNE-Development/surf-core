package dev.slne.surf.core.api.velocity.command.argument

import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType
import com.velocitypowered.api.command.CommandSource
import com.velocitypowered.api.command.VelocityBrigadierMessage
import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.CommandTree
import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CommandAPIArgumentType
import dev.jorel.commandapi.executors.CommandArguments
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.player.PlayerViewer
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.velocity.util.asPlayerViewer

/**
 * A player online anywhere in the network, resolved to their [SurfPlayer]. Suggests and accepts
 * only players the sender may see ([SurfCoreApi.canSee]); a vanished player the sender may not
 * see fails exactly like an offline or unknown one.
 */
open class PlayerArgument(nodeName: String) :
    Argument<SurfPlayer>(nodeName, StringArgumentType::string) {
    override fun getPrimitiveType(): Class<SurfPlayer> {
        return SurfPlayer::class.java
    }

    override fun getArgumentType(): CommandAPIArgumentType? {
        return CommandAPIArgumentType.PRIMITIVE_STRING
    }

    override fun <Source> parseArgument(
        cmdCtx: CommandContext<Source>,
        key: String,
        previousArgs: CommandArguments,
    ): SurfPlayer = SurfCoreApi.onlinePlayer(StringArgumentType.getString(cmdCtx, key))
        ?.takeIf { SurfCoreApi.canSee(cmdCtx.source.viewer(), it) }
        ?: throw SimpleCommandExceptionType(
            VelocityBrigadierMessage.tooltip(
                buildText {
                    appendErrorPrefix()
                    error("Der Spieler wurde nicht gefunden.")
                }
            )
        ).create()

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

internal fun Any?.viewer(): PlayerViewer =
    (this as? CommandSource)?.asPlayerViewer() ?: PlayerViewer.CONSOLE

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
