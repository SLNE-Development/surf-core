package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.worldArgument
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.paper.essentials.util.permission.EssentialsPermissionRegistry
import org.bukkit.Bukkit
import org.bukkit.World

fun listCommand() = commandTree("list") {
    withPermission(EssentialsPermissionRegistry.LIST_COMMAND)
    anyExecutor { executor, _ ->
        val onlinePlayers = Bukkit.getOnlinePlayers()
        val maxCount = Bukkit.getMaxPlayers()

        if (onlinePlayers.isEmpty()) {
            executor.sendText {
                appendErrorPrefix()
                error("Es sind aktuell keine Spieler online.")
            }
            return@anyExecutor
        }

        executor.sendText {
            appendInfoPrefix()
            info("Es sind aktuell ")
            variableValue(onlinePlayers.size)
            info(" von ")
            variableValue(maxCount)
            info(" Spielern online.")
        }
    }
    worldArgument("world") {
        withPermission(EssentialsPermissionRegistry.LIST_COMMAND_WORLD)
        anyExecutor { executor, args ->
            val world: World by args
            val playersInWorld = world.players

            if (playersInWorld.isEmpty()) {
                executor.sendText {
                    appendErrorPrefix()
                    error("In der Welt ")
                    variableValue(world.name)
                    error(" sind aktuell keine Spieler online.")
                }
                return@anyExecutor
            }

            executor.sendText {
                appendInfoPrefix()
                info("In der Welt ")
                variableValue(world.name)
                info(" sind aktuell ")
                variableValue(playersInWorld.size)
                info(" Spieler online.")
            }
        }
    }
}