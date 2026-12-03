package dev.slne.surf.core.paper.command

import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CustomArgument
import dev.jorel.commandapi.arguments.StringArgument
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.paper.util.asPlayerViewer
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.client.i18n.translate
import org.bukkit.Bukkit
import org.bukkit.entity.Player

/*
 * The local player argument of the Paper commands. Network-wide players use the API's
 * `playerArgument` / `offlinePlayerArgument` (dev.slne.surf.core.api.paper.command.argument).
 * Suggestions and resolution go through SurfCoreApi.canSee, so a vanished player is neither
 * suggested to nor resolved for a sender that may not see them.
 */

/**
 * A player on this server, resolved to the Bukkit [Player]. Suggests and accepts only players the
 * sender may see; anybody else fails with [CommandMessages.PLAYER_NOT_FOUND_KEY].
 */
class VisibleLocalPlayerArgument(nodeName: String) :
    CustomArgument<Player, String>(StringArgument(nodeName), { info ->
        Bukkit.getPlayerExact(info.input)
            ?.takeIf { SurfCoreApi.canSee(info.sender.asPlayerViewer(), SurfPlayer(it.uniqueId)) }
            // CommandAPI only turns a CustomArgumentException into the message; anything else
            // (failCommand's exception included) becomes its raw "Error in executing command".
            ?: throw CustomArgument.CustomArgumentException.fromAdventureComponent(
                info.sender.translate(CommandMessages.PLAYER_NOT_FOUND_KEY)
            )
    }) {
    init {
        replaceSuggestions(ArgumentSuggestions.stringCollection { info ->
            val viewer = info.sender.asPlayerViewer()
            val input = info.currentArg.orEmpty()
            Bukkit.getOnlinePlayers()
                .filter { it.name.startsWith(input, ignoreCase = true) && SurfCoreApi.canSee(viewer, SurfPlayer(it.uniqueId)) }
                .map { it.name }
        })
    }
}

fun CommandAPICommand.visibleLocalPlayerArgument(nodeName: String, optional: Boolean = false): CommandAPICommand =
    withArguments(VisibleLocalPlayerArgument(nodeName).setOptional(optional))
