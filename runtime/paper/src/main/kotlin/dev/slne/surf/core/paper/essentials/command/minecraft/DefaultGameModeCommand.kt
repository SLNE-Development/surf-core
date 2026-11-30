package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.multiLiteralArgument
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.command.argument.hasPermissionForGameMode
import org.bukkit.Bukkit
import org.bukkit.GameMode

/** The literals of vanilla's `minecraft:gamemode` argument. */
internal val VANILLA_GAME_MODE_LITERALS = arrayOf("survival", "creative", "adventure", "spectator")

internal fun gameModeOfLiteral(literal: String): GameMode? =
    GameMode.entries.firstOrNull { it.name.equals(literal, ignoreCase = true) }

/** `defaultgamemode [<gamemode>]` from any source; without an argument it shows the current mode. */
fun defaultGameModeCommand() = commandTree("defaultgamemode") {
    withPermission(CorePermissions.Essentials.GAME_MODE_COMMAND_DEFAULT)
    anyExecutor { executor, _ ->
        executor.sendText {
            appendInfoPrefix()
            info("Der Standard-Spielmodus ist zurzeit auf ")
            translatable(Bukkit.getDefaultGameMode().translationKey()).color(Colors.VARIABLE_VALUE)
            info(" gesetzt.")
        }
    }

    multiLiteralArgument("gamemode", *VANILLA_GAME_MODE_LITERALS) {
        anyExecutor { executor, args ->
            val gamemode: String by args
            val gameMode = gameModeOfLiteral(gamemode) ?: return@anyExecutor

            if (!hasPermissionForGameMode(executor, gameMode)) {
                executor.sendText {
                    appendErrorPrefix()
                    error("Du hast keine Berechtigung für diesen Spielmodus.")
                }
                return@anyExecutor
            }

            if (gameMode == Bukkit.getDefaultGameMode()) {
                executor.sendText {
                    appendErrorPrefix()
                    error("Der Standard-Spielmodus ist bereits auf ")
                    translatable(gameMode.translationKey()).color(Colors.VARIABLE_VALUE)
                    error(" gesetzt.")
                }
                return@anyExecutor
            }

            Bukkit.setDefaultGameMode(gameMode)

            executor.sendText {
                appendSuccessPrefix()
                success("Du hast den Standard-Spielmodus auf ")
                translatable(gameMode.translationKey()).color(Colors.VARIABLE_VALUE)
                success(" gesetzt.")
            }
        }
    }
}
