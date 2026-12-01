package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.multiLiteralArgument
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.command.argument.hasPermissionForGameMode
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.GameMode

/** The literals of vanilla's `minecraft:gamemode` argument. */
internal val VANILLA_GAME_MODE_LITERALS = arrayOf("survival", "creative", "adventure", "spectator")

internal fun gameModeOfLiteral(literal: String): GameMode? =
    GameMode.entries.firstOrNull { it.name.equals(literal, ignoreCase = true) }

/** The client-translated name of [gameMode] in the variable colour, for a `{gamemode}` placeholder. */
internal fun gameModeComponent(gameMode: GameMode): Component =
    Component.translatable(gameMode.translationKey(), Colors.VARIABLE_VALUE)

/** `defaultgamemode [<gamemode>]` from any source; without an argument it shows the current mode. */
fun defaultGameModeCommand() = commandTree("defaultgamemode") {
    withPermission(CorePermissions.Essentials.GAME_MODE_COMMAND_DEFAULT)
    anyExecutor { executor, _ ->
        executor.sendTranslated(
            "essentials.defaultgamemode.current",
            "gamemode" to gameModeComponent(Bukkit.getDefaultGameMode()),
        )
    }

    multiLiteralArgument("gamemode", *VANILLA_GAME_MODE_LITERALS) {
        anyExecutor { executor, args ->
            val gamemode: String by args
            val gameMode = gameModeOfLiteral(gamemode) ?: return@anyExecutor

            if (!hasPermissionForGameMode(executor, gameMode)) {
                executor.sendTranslated("essentials.gamemode.no-permission")
                return@anyExecutor
            }

            if (gameMode == Bukkit.getDefaultGameMode()) {
                executor.sendTranslated("essentials.defaultgamemode.already", "gamemode" to gameModeComponent(gameMode))
                return@anyExecutor
            }

            Bukkit.setDefaultGameMode(gameMode)

            executor.sendTranslated("essentials.defaultgamemode.set", "gamemode" to gameModeComponent(gameMode))
        }
    }
}
