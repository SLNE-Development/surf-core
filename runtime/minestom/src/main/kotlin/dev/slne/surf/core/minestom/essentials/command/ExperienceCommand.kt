package dev.slne.surf.core.minestom.essentials.command

import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.commandTree
import dev.slne.surf.api.minestom.command.dsl.integerArgument
import dev.slne.surf.api.minestom.command.dsl.literalArgument
import dev.slne.surf.api.minestom.command.dsl.playerArgument
import dev.slne.surf.api.minestom.command.dsl.playersArgument
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.command.failCommand
import dev.slne.surf.core.minestom.essentials.util.ExperienceMath
import net.minestom.server.command.CommandSender
import net.minestom.server.entity.Player

private var Player.experience: ExperienceMath.State
    get() = ExperienceMath.State(level, ExperienceMath.progressToPoints(level, exp))
    set(value) {
        level = value.level
        exp = ExperienceMath.pointsToProgress(value.level, value.points)
    }

private enum class XpUnit { POINTS, LEVELS }

/** `/experience` (`/xp`) after the vanilla tree; `set` changes what the player sees (level and bar). */
fun experienceCommand() = commandTree("experience") {
    withAliases("xp")
    withPermission(CorePermissions.Essentials.EXPERIENCE_COMMAND)

    literalArgument("add") {
        playersArgument("target") {
            integerArgument("amount") {
                anyExecutor { sender, args -> add(sender, args.get("target"), args.get("amount"), XpUnit.POINTS) }
                literalArgument("points") {
                    anyExecutor { sender, args -> add(sender, args.get("target"), args.get("amount"), XpUnit.POINTS) }
                }
                literalArgument("levels") {
                    anyExecutor { sender, args -> add(sender, args.get("target"), args.get("amount"), XpUnit.LEVELS) }
                }
            }
        }
    }

    literalArgument("set") {
        playersArgument("target") {
            integerArgument("amount", min = 0) {
                anyExecutor { sender, args -> set(sender, args.get("target"), args.get("amount"), XpUnit.POINTS) }
                literalArgument("points") {
                    anyExecutor { sender, args -> set(sender, args.get("target"), args.get("amount"), XpUnit.POINTS) }
                }
                literalArgument("levels") {
                    anyExecutor { sender, args -> set(sender, args.get("target"), args.get("amount"), XpUnit.LEVELS) }
                }
            }
        }
    }

    literalArgument("query") {
        playerArgument("target") {
            literalArgument("points") {
                anyExecutor { sender, args -> query(sender, args.get("target"), XpUnit.POINTS) }
            }
            literalArgument("levels") {
                anyExecutor { sender, args -> query(sender, args.get("target"), XpUnit.LEVELS) }
            }
        }
    }
}

private fun add(sender: CommandSender, players: List<Player>, amount: Int, unit: XpUnit) {
    for (player in players) {
        player.experience = when (unit) {
            XpUnit.POINTS -> ExperienceMath.addPoints(player.experience, amount)
            XpUnit.LEVELS -> player.experience.copy(level = ExperienceMath.addLevels(player.level, amount))
        }
    }

    val removing = amount < 0
    sender.sendText {
        appendSuccessPrefix()
        success("Du hast ")
        variableValue(Math.abs(amount.toLong()).toString())
        success(if (unit == XpUnit.LEVELS) " Erfahrungsstufen " else " Erfahrungspunkte ")
        success(if (removing) "von " else "an ")
        if (players.size == 1) {
            variableValue(players.first().username)
        } else {
            variableValue(players.size.toString())
            success(" Spieler")
        }
        success(if (removing) " entfernt." else " vergeben.")
    }
}

private fun set(sender: CommandSender, players: List<Player>, amount: Int, unit: XpUnit) {
    for (player in players) {
        when (unit) {
            XpUnit.LEVELS -> player.experience = player.experience.copy(level = amount)
            XpUnit.POINTS -> {
                // Vanilla sets the points within the current level and refuses more than the level holds.
                if (amount >= ExperienceMath.pointsForNextLevel(player.level)) {
                    failCommand("Die Erfahrungspunkte von ${player.username} können nicht über das Maximum der aktuellen Stufe gesetzt werden.")
                }
                player.experience = player.experience.copy(points = amount)
            }
        }
    }

    sender.sendText {
        appendSuccessPrefix()
        success(if (unit == XpUnit.LEVELS) "Du hast die Erfahrungsstufe auf " else "Du hast die Erfahrungspunkte auf ")
        variableValue(amount)
        success(" für ")
        if (players.size == 1) {
            variableValue(players.first().username)
        } else {
            variableValue(players.size.toString())
            success(" Spieler")
        }
        success(" gesetzt.")
    }
}

private fun query(sender: CommandSender, player: Player, unit: XpUnit) {
    val value = if (unit == XpUnit.LEVELS) player.level else player.experience.points
    sender.sendText {
        appendSuccessPrefix()
        variableValue(player.username)
        success(" hat ")
        variableValue(value.toString())
        success(
            when (unit) {
                XpUnit.LEVELS -> if (value == 1) " Erfahrungsstufe." else " Erfahrungsstufen."
                XpUnit.POINTS -> if (value == 1) " Erfahrungspunkt." else " Erfahrungspunkte."
            }
        )
    }
}
