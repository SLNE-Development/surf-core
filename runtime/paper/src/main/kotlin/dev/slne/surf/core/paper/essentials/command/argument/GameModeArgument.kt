package dev.slne.surf.core.paper.essentials.command.argument

import dev.jorel.commandapi.CommandTree
import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CustomArgument
import dev.jorel.commandapi.arguments.StringArgument
import dev.slne.surf.core.core.common.permission.CorePermissions
import org.bukkit.GameMode
import org.bukkit.permissions.Permissible

class GameModeArgument(nodeName: String) :
    CustomArgument<GameMode, String>(StringArgument(nodeName), { info ->
        val input = info.input.lowercase()
        val sender = info.sender
        val gameMode = getGameMode(input)
            ?: throw translatedArgumentError(sender, "essentials.gamemode.not-found")

        if (sender != null && !hasPermissionForGameMode(sender, gameMode)) {
            throw translatedArgumentError(sender, "essentials.gamemode.no-permission")
        }

        gameMode
    }) {

    init {
        replaceSuggestions(
            ArgumentSuggestions.stringCollection { sender ->
                GameMode.entries
                    .filter { hasPermissionForGameMode(sender.sender, it) }
                    .map { it.name.lowercase() }
            }
        )
    }
}

fun hasPermissionForGameMode(permissible: Permissible, gameMode: GameMode) =
    permissible.hasPermission(permissionForGameMode(gameMode))

fun permissionForGameMode(gameMode: GameMode) = CorePermissions.Essentials.gameMode(gameMode.name)

private fun getGameMode(gameModeValue: String) = when (gameModeValue) {
    "survival", "s", "0" -> GameMode.SURVIVAL
    "creative", "c", "1" -> GameMode.CREATIVE
    "adventure", "a", "2" -> GameMode.ADVENTURE
    "spectator", "sp", "3" -> GameMode.SPECTATOR
    else -> null
}

inline fun Argument<*>.gameModeArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): Argument<*> = then(
    GameModeArgument(nodeName).setOptional(optional).apply(block)
)

inline fun CommandTree.gameModeArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): CommandTree = then(
    GameModeArgument(nodeName).setOptional(optional).apply(block)
)
