package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.getValue
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.api.paper.command.argument.OfflinePlayerArgument
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.core.common.player.lastKnownNameOrUuid
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.anyExecutorSuspend
import dev.slne.surf.core.paper.command.failCommand
import dev.slne.surf.core.paper.essentials.command.argument.GameModeArgument
import dev.slne.surf.core.paper.essentials.util.util.setOfflineGameMode
import kotlinx.coroutines.Deferred
import org.bukkit.Bukkit
import org.bukkit.GameMode

/**
 * `/surfcore essentials gmoffline <gamemode> <player>`: changes the stored game mode of a player
 * who is not on this server (a player online here is changed directly).
 */
fun gameModeOfflineAction() = PaperAdminAction(
    "gmoffline",
    CorePermissions.Essentials.GAME_MODE_COMMAND_OFFLINE,
    "Ändert den Spielmodus eines Offline-Spielers",
    "<gamemode> <player>",
) {
    withArguments(GameModeArgument("gamemode"), OfflinePlayerArgument("player"))

    anyExecutorSuspend { sender, args ->
        val gamemode: GameMode by args
        val player: Deferred<SurfPlayer?> by args

        val surfPlayer = player.await() ?: failCommand(CommandMessages.PLAYER_NOT_FOUND)
        val online = Bukkit.getPlayer(surfPlayer.uuid)

        if (online != null) {
            online.runOwned { it.gameMode = gamemode }
        } else {
            Bukkit.getOfflinePlayer(surfPlayer.uuid).setOfflineGameMode(gamemode)
        }

        val name = surfPlayer.lastKnownNameOrUuid()
        sender.sendText {
            appendSuccessPrefix()
            success("Der Spielmodus von ")
            variableValue(name)
            success(" wurde zu ")
            translatable(gamemode.translationKey()).color(Colors.VARIABLE_VALUE)
            success(" geändert.")
        }
    }
}
