package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.getValue
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.core.api.paper.command.argument.OfflinePlayerArgument
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.core.common.player.lastKnownNameOrUuid
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.anyExecutorSuspend
import dev.slne.surf.core.paper.essentials.command.argument.GameModeArgument
import dev.slne.surf.core.paper.essentials.util.util.setOfflineGameMode
import kotlinx.coroutines.Deferred
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.GameMode

/**
 * `/surfcore essentials gmoffline <gamemode> <player>`: changes the stored game mode of a player
 * who is not on this server (a player online here is changed directly).
 */
fun gameModeOfflineAction() = PaperAdminAction(
    "gmoffline",
    CorePermissions.Essentials.GAME_MODE_COMMAND_OFFLINE,
    "essentials.admin.help.gmoffline",
    "<gamemode> <player>",
) {
    withArguments(GameModeArgument("gamemode"), OfflinePlayerArgument("player"))

    anyExecutorSuspend { sender, args ->
        val gamemode: GameMode by args
        val player: Deferred<SurfPlayer?> by args

        val surfPlayer = player.await() ?: sender.failTranslated("common.command.player-not-found")
        val online = Bukkit.getPlayer(surfPlayer.uuid)

        if (online != null) {
            online.runOwned { it.gameMode = gamemode }
        } else {
            if (!Bukkit.getOfflinePlayer(surfPlayer.uuid).setOfflineGameMode(gamemode)) {
                sender.failTranslated("essentials.offline.no-data", "player" to surfPlayer.lastKnownNameOrUuid())
            }
        }

        sender.sendTranslated(
            "essentials.gmoffline.changed",
            "player" to surfPlayer.lastKnownNameOrUuid(),
            "gamemode" to Component.translatable(gamemode.translationKey(), Colors.VARIABLE_VALUE),
        )
    }
}
