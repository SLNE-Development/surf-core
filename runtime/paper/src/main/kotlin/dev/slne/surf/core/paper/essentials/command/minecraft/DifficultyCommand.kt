package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.command.argument.difficulty
import dev.slne.surf.core.paper.essentials.command.argument.difficultyArgument
import org.bukkit.Bukkit
import org.bukkit.World

/**
 * `difficulty [peaceful|easy|normal|hard] [<world>]` from any source: the query shows the source's
 * world (console: main world), without a world every world is set like vanilla.
 */
fun difficultyCommand() = commandTree("difficulty") {
    withPermission(CorePermissions.Essentials.DIFFICULTY_COMMAND)
    anyExecutor { executor, _ ->
        val world = executor.commandSourceWorld()
        executor.sendText {
            appendInfoPrefix()
            info("Der Schwierigkeitsgrad der Welt ")
            variableValue(world.name)
            info(" ist auf ")
            translatable(world.difficulty.translationKey()).colorIfAbsent(Colors.VARIABLE_VALUE)
            info(" gesetzt.")
        }
    }
    difficultyArgument("difficulty") {
        anyExecutor { executor, args ->
            val difficulty = args.difficulty("difficulty")
            val worlds = Bukkit.getWorlds()

            if (worlds.all { it.difficulty == difficulty }) {
                executor.sendText {
                    appendErrorPrefix()
                    error("Der Schwierigkeitsgrad aller Welten ist bereits auf ")
                    translatable(difficulty.translationKey()).colorIfAbsent(Colors.VARIABLE_VALUE)
                    error(" gesetzt.")
                }
                return@anyExecutor
            }

            worlds.forEach { it.difficulty = difficulty }
            executor.sendText {
                appendSuccessPrefix()
                success("Du hast den Schwierigkeitsgrad aller Welten auf ")
                translatable(difficulty.translationKey()).colorIfAbsent(Colors.VARIABLE_VALUE)
                success(" gesetzt.")
            }
        }

        worldArgument("world") {
            anyExecutor { executor, args ->
                val difficulty = args.difficulty("difficulty")
                val world: World by args

                if (difficulty == world.difficulty) {
                    executor.sendText {
                        appendErrorPrefix()
                        error("Der Schwierigkeitsgrad der Welt ")
                        variableValue(world.name)
                        error(" ist bereits auf ")
                        translatable(difficulty.translationKey()).colorIfAbsent(Colors.VARIABLE_VALUE)
                        error(" gesetzt.")
                    }
                    return@anyExecutor
                }

                world.difficulty = difficulty

                executor.sendText {
                    appendSuccessPrefix()
                    success("Du hast den Schwierigkeitsgrad der Welt ")
                    variableValue(world.name)
                    success(" auf ")
                    translatable(difficulty.translationKey()).colorIfAbsent(Colors.VARIABLE_VALUE)
                    success(" gesetzt.")
                }
            }
        }
    }
}
