package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.getValue
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.paper.essentials.command.argument.gameModeArgument
import dev.slne.surf.core.paper.essentials.util.permission.EssentialsPermissionRegistry
import org.bukkit.Bukkit
import org.bukkit.GameMode

fun defaultGameModeCommand() = commandTree("defaultgamemode") {
    withPermission(EssentialsPermissionRegistry.GAME_MODE_COMMAND_DEFAULT)
    anyExecutor { executor, _ ->
        executor.sendText {
            appendInfoPrefix()
            info("Der Standard-Spielmodus ist zurzeit auf ")
            translatable(Bukkit.getDefaultGameMode().translationKey()).color(Colors.VARIABLE_VALUE)
            info("gesetzt.")
        }
    }

    gameModeArgument("gameMode") {
        anyExecutor { executor, args ->
            val gameMode: GameMode by args
            val defaultGameMode = Bukkit.getDefaultGameMode()

            if (gameMode == defaultGameMode) {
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