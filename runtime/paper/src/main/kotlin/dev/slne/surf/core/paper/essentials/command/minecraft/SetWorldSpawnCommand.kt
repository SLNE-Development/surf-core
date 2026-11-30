package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.paper.essentials.util.permission.EssentialsPermissionRegistry
import org.bukkit.Location
import org.bukkit.World

fun setWorldSpawnCommand() = commandTree("setworldspawn") {
    withPermission(EssentialsPermissionRegistry.SET_WORLD_SPAWN_COMMAND)
    playerExecutor { player, _ ->
        player.world.spawnLocation = player.location

        player.sendText {
            appendSuccessPrefix()
            success("Der Wiedereinstiegspunkt der Welt ")
            variableValue(player.world.name)
            success(" wurde geändert.")
        }
    }

    locationArgument("location") {
        playerExecutor { player, args ->
            val location: Location by args
            val world = player.world

            world.spawnLocation = location

            player.sendText {
                appendSuccessPrefix()
                success("Der Wiedereinstiegspunkt der Welt ")
                variableValue(world.name)
                success(" wurde geändert.")
            }
        }

        worldArgument("world") {
            anyExecutor { executor, args ->
                val location: Location by args
                val world: World by args

                world.spawnLocation = location

                executor.sendText {
                    appendSuccessPrefix()
                    success("Der Wiedereinstiegspunkt der Welt ")
                    variableValue(world.name)
                    success(" wurde geändert.")
                }
            }
        }
    }
}