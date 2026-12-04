package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentManyPlayers
import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentOnePlayer
import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.command.failTranslated
import dev.slne.surf.core.paper.essentials.command.forEachOwned
import dev.slne.surf.core.paper.essentials.command.runOwned
import dev.slne.surf.core.paper.essentials.command.targetPlaceholders
import org.bukkit.entity.Player

private enum class ExperienceUnit { POINTS, LEVELS }

fun experienceCommand() = commandTree("experience") {
    withAliases("xp")
    withPermission(CorePermissions.Essentials.EXPERIENCE_COMMAND)

    literalArgument("add") {
        visibleEntitySelectorArgumentManyPlayers("targets") {
            integerArgument("amount") {
                addExecutor(ExperienceUnit.POINTS, sign = 1)
                literalArgument("levels") { addExecutor(ExperienceUnit.LEVELS, sign = 1) }
                literalArgument("points") { addExecutor(ExperienceUnit.POINTS, sign = 1) }
            }
        }
    }

    // essentials addition: the same as `add` with a negative amount.
    literalArgument("remove") {
        visibleEntitySelectorArgumentManyPlayers("targets") {
            integerArgument("amount") {
                addExecutor(ExperienceUnit.POINTS, sign = -1)
                literalArgument("levels") { addExecutor(ExperienceUnit.LEVELS, sign = -1) }
                literalArgument("points") { addExecutor(ExperienceUnit.POINTS, sign = -1) }
            }
        }
    }

    literalArgument("query") {
        visibleEntitySelectorArgumentOnePlayer("target") {
            // essentials addition: levels and points in one message.
            anyExecutor { executor, args ->
                val target: Player by args
                executor.sendTranslated(
                    "essentials.experience.query",
                    "target" to target.name,
                    "levels" to target.level,
                    "points" to target.pointsInLevel(),
                )
            }
            literalArgument("levels") {
                anyExecutor { executor, args ->
                    val target: Player by args
                    executor.sendTranslated(
                        "essentials.experience.query-levels",
                        "target" to target.name,
                        "levels" to target.level,
                    )
                }
            }
            literalArgument("points") {
                anyExecutor { executor, args ->
                    val target: Player by args
                    executor.sendTranslated(
                        "essentials.experience.query-points",
                        "target" to target.name,
                        "points" to target.pointsInLevel(),
                    )
                }
            }
        }
    }

    literalArgument("set") {
        visibleEntitySelectorArgumentManyPlayers("targets") {
            integerArgument("amount", min = 0) {
                setExecutor(ExperienceUnit.POINTS)
                literalArgument("levels") { setExecutor(ExperienceUnit.LEVELS) }
                literalArgument("points") { setExecutor(ExperienceUnit.POINTS) }
            }
        }
    }
}

private fun Player.pointsInLevel() = experiencePointsInLevel(exp, experiencePointsNeededForNextLevel)

private fun Argument<*>.addExecutor(unit: ExperienceUnit, sign: Int) {
    anyExecutor { executor, args ->
        val targets: Collection<Player> by args
        val amount: Int by args

        targets.forEach { target ->
            target.runOwned {
                when (unit) {
                    ExperienceUnit.POINTS -> it.giveExp(amount * sign)
                    ExperienceUnit.LEVELS -> it.giveExpLevels(amount * sign)
                }
            }
        }

        val key = when {
            unit == ExperienceUnit.LEVELS && sign > 0 -> "essentials.experience.added-levels"
            unit == ExperienceUnit.LEVELS -> "essentials.experience.removed-levels"
            sign > 0 -> "essentials.experience.added-points"
            else -> "essentials.experience.removed-points"
        }
        executor.sendTranslated(key, *targetPlaceholders(executor.language(), targets), "amount" to amount)
    }
}

private fun Argument<*>.setExecutor(unit: ExperienceUnit) {
    anyExecutor { executor, args ->
        val targets: Collection<Player> by args
        val amount: Int by args

        executor.forEachOwned(targets, { player ->
            when (unit) {
                ExperienceUnit.LEVELS -> {
                    player.level = amount
                    true
                }
                // Vanilla: points within the current level; players whose level needs fewer points are skipped.
                ExperienceUnit.POINTS -> {
                    val progress = experienceProgressForPoints(amount, player.experiencePointsNeededForNextLevel)
                    if (progress != null) player.exp = progress
                    progress != null
                }
            }
        }) { results ->
            val changed = results.filter { it.second }.map { it.first }
            if (changed.isEmpty()) executor.failTranslated("essentials.experience.points-too-high")

            executor.sendTranslated(
                if (unit == ExperienceUnit.LEVELS) "essentials.experience.set-levels" else "essentials.experience.set-points",
                *targetPlaceholders(executor.language(), changed),
                "amount" to amount,
            )
        }
    }
}
