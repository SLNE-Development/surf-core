package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.slne.surf.core.paper.essentials.command.runGlobal
import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.command.argument.difficulty
import dev.slne.surf.core.paper.essentials.command.argument.difficultyArgument
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.Difficulty
import org.bukkit.World

/**
 * `difficulty [peaceful|easy|normal|hard] [<world>]` from any source: the query shows the source's
 * world (console: main world), without a world every world is set like vanilla.
 */
fun difficultyCommand() = commandTree("difficulty") {
    withPermission(CorePermissions.Essentials.DIFFICULTY_COMMAND)
    anyExecutor { executor, _ ->
        val world = executor.commandSourceWorld()
        executor.sendTranslated(
            "essentials.difficulty.query",
            "world" to world.name,
            "difficulty" to difficultyComponent(world.difficulty),
        )
    }
    difficultyArgument("difficulty") {
        anyExecutor { executor, args ->
            val difficulty = args.difficulty("difficulty")
            val worlds = Bukkit.getWorlds()

            if (worlds.all { it.difficulty == difficulty }) {
                executor.sendTranslated("essentials.difficulty.already-all", "difficulty" to difficultyComponent(difficulty))
                return@anyExecutor
            }

            runGlobal { worlds.forEach { it.difficulty = difficulty } }
            executor.sendTranslated("essentials.difficulty.set-all", "difficulty" to difficultyComponent(difficulty))
        }

        worldArgument("world") {
            anyExecutor { executor, args ->
                val difficulty = args.difficulty("difficulty")
                val world: World by args

                if (difficulty == world.difficulty) {
                    executor.sendTranslated(
                        "essentials.difficulty.already-world",
                        "world" to world.name,
                        "difficulty" to difficultyComponent(difficulty),
                    )
                    return@anyExecutor
                }

                runGlobal { world.difficulty = difficulty }

                executor.sendTranslated(
                    "essentials.difficulty.set-world",
                    "world" to world.name,
                    "difficulty" to difficultyComponent(difficulty),
                )
            }
        }
    }
}

private fun difficultyComponent(difficulty: Difficulty): Component =
    Component.translatable(difficulty.translationKey()).colorIfAbsent(Colors.VARIABLE_VALUE)
