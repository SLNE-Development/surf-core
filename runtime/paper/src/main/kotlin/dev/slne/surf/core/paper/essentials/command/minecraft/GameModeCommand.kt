package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.failCommand
import dev.slne.surf.core.paper.essentials.command.argument.gameModeArgument
import org.bukkit.GameMode
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

/**
 * `/gamemode <gamemode> [<target>]` (`/gm`) after the vanilla 26.3 tree, for any source; without
 * `<target>` the executing player's game mode changes. Keeps the per-mode permissions and the
 * short mode names of [dev.slne.surf.core.paper.essentials.command.argument.GameModeArgument].
 */
fun gameModeCommand() = commandTree("gamemode") {
    withAliases("gm")
    withPermission(CorePermissions.Essentials.GAME_MODE_COMMAND)
    gameModeArgument("gamemode") {
        nativeExecutor { sender, args ->
            val gameMode = args["gamemode"] as GameMode
            val player = sender.callee as? Player
                ?: failCommand("Dieser Befehl kann nur von einem Spieler ausgeführt werden.")

            player.gameMode = gameMode
            sender.sendText {
                appendSuccessPrefix()
                success("Dein Spielmodus wurde zu ")
                translatable(gameMode.translationKey()).color(Colors.VARIABLE_VALUE)
                success(" geändert.")
            }
        }

        entitySelectorArgumentManyPlayers("target", allowEmpty = false) {
            withPermission(CorePermissions.Essentials.GAME_MODE_COMMAND_OTHERS)
            anyExecutor { executor, args ->
                val gameMode = args["gamemode"] as GameMode
                @Suppress("UNCHECKED_CAST")
                val players = args["target"] as Collection<Player>

                setGameModes(executor, players, gameMode)
            }
        }
    }
}

private fun setGameModes(executor: CommandSender, players: Collection<Player>, gameMode: GameMode) {
    players.forEach { it.gameMode = gameMode }

    executor.sendText {
        appendSuccessPrefix()
        success("Der Spielmodus von ")

        if (players.size == 1) {
            variableValue(players.first().name)
        } else {
            variableValue("${players.size} Spielern")
        }

        success(" wurde zu ")
        translatable(gameMode.translationKey()).color(Colors.VARIABLE_VALUE)
        success(" geändert.")
    }

    for (player in players) {
        player.sendText {
            appendInfoPrefix()
            info("Dein Spielmodus wurde zu ")
            translatable(gameMode.translationKey()).color(Colors.VARIABLE_VALUE)
            info(" geändert.")
        }
    }
}
