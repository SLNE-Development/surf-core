package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.entitySelectorArgumentOnePlayer
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.playerExecutor
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.paper.essentials.util.permission.EssentialsPermissionRegistry
import org.bukkit.GameMode
import org.bukkit.entity.Player

fun spectateCommand() = commandTree("spectate") {
    withPermission(EssentialsPermissionRegistry.SPECTATE_COMMAND)
    playerExecutor { player, _ ->
        val target = player.spectatorTarget ?: run {
            player.sendText {
                appendErrorPrefix()
                error("Du beobachtest gerade keinen Spieler.")
            }
            return@playerExecutor
        }

        player.spectatorTarget = null

        player.sendText {
            appendSuccessPrefix()
            success("Du beobachtest nun nicht mehr ")
            variableValue(target.name)
            success(".")
        }
    }

    entitySelectorArgumentOnePlayer("user") {
        playerExecutor { player, args ->
            val user: Player by args

            player.gameMode = GameMode.SPECTATOR
            player.spectatorTarget = user

            player.sendText {
                appendSuccessPrefix()
                success("Du beobachtest nun ")
                variableValue(user.name)
                success(".")
            }
        }

        entitySelectorArgumentOnePlayer("target") {
            withPermission(EssentialsPermissionRegistry.SPECTATE_COMMAND_OTHERS)
            playerExecutor { executor, args ->
                val user: Player by args
                val target: Player by args

                user.gameMode = GameMode.SPECTATOR
                user.spectatorTarget = target

                executor.sendText {
                    appendSuccessPrefix()
                    variableValue(user.name)
                    success(" beobachtet nun ")
                    variableValue(target.name)
                    success(".")
                }

                user.sendText {
                    appendSuccessPrefix()
                    success("Du beobachtest nun ")
                    variableValue(target.name)
                    success(".")
                }
            }
        }
    }
}