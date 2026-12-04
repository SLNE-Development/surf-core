package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentManyPlayers
import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.command.argument.gameModeArgument
import dev.slne.surf.core.paper.essentials.command.failTranslated
import dev.slne.surf.core.paper.essentials.command.forEachOwned
import net.kyori.adventure.text.Component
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
                ?: sender.failTranslated("essentials.common.players-only")

            sender.forEachOwned(listOf(player), { it.changeGameMode(gameMode) }) { results ->
                if (results.none { it.second }) sender.failTranslated("essentials.gamemode.unchanged")
                sender.sendTranslated("essentials.gamemode.self", "gamemode" to gameModeComponent(gameMode))
            }
        }

        visibleEntitySelectorArgumentManyPlayers("target", allowEmpty = false) {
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

/** Sets [gameMode] and returns whether the player has it now (another plugin may cancel the change). */
private fun Player.changeGameMode(gameMode: GameMode): Boolean {
    this.gameMode = gameMode
    return this.gameMode == gameMode
}

private fun setGameModes(executor: CommandSender, targets: Collection<Player>, gameMode: GameMode) =
    executor.forEachOwned(targets, { it.changeGameMode(gameMode) }) { results ->
        val players = results.filter { it.second }.map { it.first }
        if (players.isEmpty()) executor.failTranslated("essentials.gamemode.unchanged")
        sendGameModeSummary(executor, players, gameMode)
    }

private fun sendGameModeSummary(executor: CommandSender, players: Collection<Player>, gameMode: GameMode) {

    // "von 3 Spielern": the dative of the common target names.
    val targets = if (players.size == 1) {
        Component.text(players.first().name, Colors.VARIABLE_VALUE)
    } else {
        SurfTranslations.translate(executor.language(), "essentials.common.targets.players-dative", "count" to players.size)
    }
    executor.sendTranslated("essentials.gamemode.summary", "targets" to targets, "gamemode" to gameModeComponent(gameMode))

    for (player in players) {
        player.sendTranslated("essentials.gamemode.target", "gamemode" to gameModeComponent(gameMode))
    }
}
