package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.core.messages.builder.SurfComponentBuilder
import dev.slne.surf.core.core.common.permission.CorePermissions
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

private enum class ExperienceUnit { POINTS, LEVELS }

fun experienceCommand() = commandTree("experience") {
    withAliases("xp")
    withPermission(CorePermissions.Essentials.EXPERIENCE_COMMAND)

    literalArgument("add") {
        entitySelectorArgumentManyPlayers("targets") {
            integerArgument("amount") {
                addExecutor(ExperienceUnit.POINTS, sign = 1)
                literalArgument("levels") { addExecutor(ExperienceUnit.LEVELS, sign = 1) }
                literalArgument("points") { addExecutor(ExperienceUnit.POINTS, sign = 1) }
            }
        }
    }

    // essentials addition: the same as `add` with a negative amount.
    literalArgument("remove") {
        entitySelectorArgumentManyPlayers("targets") {
            integerArgument("amount") {
                addExecutor(ExperienceUnit.POINTS, sign = -1)
                literalArgument("levels") { addExecutor(ExperienceUnit.LEVELS, sign = -1) }
                literalArgument("points") { addExecutor(ExperienceUnit.POINTS, sign = -1) }
            }
        }
    }

    literalArgument("query") {
        entitySelectorArgumentOnePlayer("target") {
            // essentials addition: levels and points in one message.
            anyExecutor { executor, args ->
                val target: Player by args
                val level = target.level
                val points = target.pointsInLevel()

                executor.sendText {
                    appendSuccessPrefix()
                    variableValue(target.name)
                    success(" hat ")
                    variableValue(level.toString())
                    success(if (level == 1) " Erfahrungsstufe" else " Erfahrungsstufen")
                    success(" und ")
                    variableValue(points.toString())
                    success(if (points == 1) " Erfahrungspunkt." else " Erfahrungspunkte.")
                }
            }
            literalArgument("levels") {
                anyExecutor { executor, args ->
                    val target: Player by args
                    executor.sendText {
                        appendSuccessPrefix()
                        variableValue(target.name)
                        success(" hat ")
                        variableValue(target.level.toString())
                        success(if (target.level == 1) " Erfahrungsstufe." else " Erfahrungsstufen.")
                    }
                }
            }
            literalArgument("points") {
                anyExecutor { executor, args ->
                    val target: Player by args
                    val points = target.pointsInLevel()
                    executor.sendText {
                        appendSuccessPrefix()
                        variableValue(target.name)
                        success(" hat ")
                        variableValue(points.toString())
                        success(if (points == 1) " Erfahrungspunkt." else " Erfahrungspunkte.")
                    }
                }
            }
        }
    }

    literalArgument("set") {
        entitySelectorArgumentManyPlayers("targets") {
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

        targets.forEach {
            when (unit) {
                ExperienceUnit.POINTS -> it.giveExp(amount * sign)
                ExperienceUnit.LEVELS -> it.giveExpLevels(amount * sign)
            }
        }

        executor.sendText {
            appendSuccessPrefix()
            success("Du hast ")
            variableValue(amount.toString())
            success(if (unit == ExperienceUnit.LEVELS) " Erfahrungsstufen " else " Erfahrungspunkte ")
            success(if (sign > 0) "an " else "von ")
            appendTargets(targets)
            success(if (sign > 0) " vergeben." else " entfernt.")
        }
    }
}

private fun Argument<*>.setExecutor(unit: ExperienceUnit) {
    anyExecutor { executor, args ->
        val targets: Collection<Player> by args
        val amount: Int by args

        val changed = when (unit) {
            ExperienceUnit.LEVELS -> targets.onEach { it.level = amount }
            // Vanilla: points within the current level; players whose level needs fewer points are skipped.
            ExperienceUnit.POINTS -> targets.filter { player ->
                val progress = experienceProgressForPoints(amount, player.experiencePointsNeededForNextLevel)
                    ?: return@filter false
                player.exp = progress
                true
            }
        }

        if (changed.isEmpty()) {
            executor.sendError(
                "Die Erfahrungspunkte müssen kleiner sein als die Punkte, die für die nächste Stufe benötigt werden."
            )
            return@anyExecutor
        }

        executor.sendText {
            appendSuccessPrefix()
            success(if (unit == ExperienceUnit.LEVELS) "Du hast die Erfahrungsstufe auf " else "Du hast die Erfahrungspunkte auf ")
            variableValue(amount)
            success(" für ")
            appendTargets(changed)
            success(" gesetzt.")
        }
    }
}

private fun SurfComponentBuilder.appendTargets(players: Collection<Player>) {
    if (players.size == 1) {
        variableValue(players.first().name)
    } else {
        variableValue(players.size.toString())
        success(" Spieler")
    }
}

private fun CommandSender.sendError(message: String) = sendText {
    appendErrorPrefix()
    error(message)
}
