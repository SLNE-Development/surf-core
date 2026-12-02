package dev.slne.surf.core.minestom.command

import dev.slne.surf.api.minestom.command.CommandAPICommand
import dev.slne.surf.api.minestom.command.argument.CustomArgument
import dev.slne.surf.api.minestom.command.argument.StringArgument
import dev.slne.surf.api.minestom.command.suggestion.ArgumentSuggestions
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.minestom.util.asPlayerViewer
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.client.i18n.translate
import net.minestom.server.MinecraftServer
import net.minestom.server.entity.Player

/*
 * The Minestom-only player argument. Players online anywhere in the network and known offline
 * players use the API's `playerArgument` / `offlinePlayerArgument`
 * (dev.slne.surf.core.api.minestom.command.argument).
 */

/**
 * A player on this server, resolved to the Minestom [Player]. Suggests and accepts only players
 * the sender may see; anybody else fails with [CommandMessages.PLAYER_NOT_FOUND_KEY].
 */
class VisibleLocalPlayerArgument(nodeName: String) :
    CustomArgument<Player, String>(StringArgument(nodeName), { info ->
        MinecraftServer.getConnectionManager().getOnlinePlayerByUsername(info.currentInput)
            ?.takeIf { SurfCoreApi.canSee(info.sender.asPlayerViewer(), SurfPlayer(it.uuid)) }
            ?: failCommand(info.sender.translate(CommandMessages.PLAYER_NOT_FOUND_KEY))
    }) {
    init {
        replaceSuggestions(ArgumentSuggestions.stringCollection { info ->
            val viewer = info.sender.asPlayerViewer()
            MinecraftServer.getConnectionManager().onlinePlayers
                .filter {
                    it.username.startsWith(info.currentArg, ignoreCase = true) &&
                            SurfCoreApi.canSee(viewer, SurfPlayer(it.uuid))
                }
                .map { it.username }
        })
    }
}

fun CommandAPICommand.visibleLocalPlayerArgument(nodeName: String, optional: Boolean = false): CommandAPICommand =
    withArguments(VisibleLocalPlayerArgument(nodeName).setOptional(optional = optional))
