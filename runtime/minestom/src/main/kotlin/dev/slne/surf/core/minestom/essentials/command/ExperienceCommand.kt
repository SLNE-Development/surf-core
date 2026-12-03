package dev.slne.surf.core.minestom.essentials.command

import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.commandTree
import dev.slne.surf.api.minestom.command.dsl.integerArgument
import dev.slne.surf.api.minestom.command.dsl.literalArgument
import dev.slne.surf.api.minestom.command.dsl.playerArgument
import dev.slne.surf.api.minestom.command.dsl.playersArgument
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.essentials.util.ExperienceMath
import dev.slne.surf.core.minestom.essentials.util.failTranslated
import dev.slne.surf.core.minestom.essentials.util.targetPlaceholders
import kotlin.math.abs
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
    val key = when {
        unit == XpUnit.LEVELS && !removing -> "essentials.experience.added-levels"
        unit == XpUnit.LEVELS -> "essentials.experience.removed-levels"
        !removing -> "essentials.experience.added-points"
        else -> "essentials.experience.removed-points"
    }
    sender.sendTranslated(key, *targetPlaceholders(sender.language(), players), "amount" to abs(amount.toLong()))
}

private fun set(sender: CommandSender, players: List<Player>, amount: Int, unit: XpUnit) {
    // Vanilla sets the points within the current level and refuses more than the level holds. Every
    // target is checked before any is changed, so a refusal leaves all of them as they were.
    if (unit == XpUnit.POINTS && players.any { amount >= ExperienceMath.pointsForNextLevel(it.level) }) {
        sender.failTranslated("essentials.experience.points-too-high")
    }
    for (player in players) {
        player.experience = when (unit) {
            XpUnit.LEVELS -> player.experience.copy(level = amount)
            XpUnit.POINTS -> player.experience.copy(points = amount)
        }
    }

    sender.sendTranslated(
        if (unit == XpUnit.LEVELS) "essentials.experience.set-levels" else "essentials.experience.set-points",
        *targetPlaceholders(sender.language(), players),
        "amount" to amount,
    )
}

private fun query(sender: CommandSender, player: Player, unit: XpUnit) {
    when (unit) {
        XpUnit.LEVELS -> sender.sendTranslated(
            "essentials.experience.query-levels",
            "target" to player.username,
            "levels" to player.level,
        )

        XpUnit.POINTS -> sender.sendTranslated(
            "essentials.experience.query-points",
            "target" to player.username,
            "points" to player.experience.points,
        )
    }
}
