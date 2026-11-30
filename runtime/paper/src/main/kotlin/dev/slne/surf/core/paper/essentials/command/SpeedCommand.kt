package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.doubleArgument
import dev.jorel.commandapi.kotlindsl.entitySelectorArgumentManyPlayers
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import org.bukkit.entity.Player

private const val DEFAULT_SPEED_FLY = 0.1f
private const val DEFAULT_SPEED_WALK = 0.2f
private const val MAX_SPEED = 10.0

/** Which speed a branch of `/surfcore essentials speed` changes. */
private enum class SpeedKind(val label: String, val walk: Boolean, val fly: Boolean) {
    BOTH("Geh- und Fluggeschwindigkeit", walk = true, fly = true),
    WALK("Gehgeschwindigkeit", walk = true, fly = false),
    FLY("Fluggeschwindigkeit", walk = false, fly = true),
}

/**
 * `/surfcore essentials speed both|walk|fly [speed] [players]`. Without a speed the default is
 * restored. Speeds go from 0 to 10.
 *
 * The action itself takes no arguments: CommandAPI appends a subcommand's literal after the
 * arguments of its parent, so optional arguments next to subcommands would break `/surfcore`.
 */
fun speedAction() = PaperAdminAction(
    "speed",
    CorePermissions.Essentials.SPEED_COMMAND,
    "Setzt die Geh- und/oder Fluggeschwindigkeit (0-10, leer = Standard)",
    "both|walk|fly [speed] [players]",
) {
    subcommand("both") {
        configureSpeed(SpeedKind.BOTH)
    }

    subcommand("walk") {
        withPermission(CorePermissions.Essentials.SPEED_COMMAND_WALK)
        configureSpeed(SpeedKind.WALK)
    }

    subcommand("fly") {
        withPermission(CorePermissions.Essentials.SPEED_COMMAND_FLY)
        configureSpeed(SpeedKind.FLY)
    }
}

private fun CommandAPICommand.configureSpeed(kind: SpeedKind) {
    doubleArgument("speed", min = 0.0, max = MAX_SPEED, optional = true)
    entitySelectorArgumentManyPlayers("players", allowEmpty = false, optional = true) {
        when (kind) {
            SpeedKind.WALK -> withPermission(CorePermissions.Essentials.SPEED_COMMAND_WALK_OTHERS)
            SpeedKind.FLY -> withPermission(CorePermissions.Essentials.SPEED_COMMAND_FLY_OTHERS)
            SpeedKind.BOTH -> withRequirement {
                it.hasPermission(CorePermissions.Essentials.SPEED_COMMAND_WALK_OTHERS) &&
                    it.hasPermission(CorePermissions.Essentials.SPEED_COMMAND_FLY_OTHERS)
            }
        }
    }

    anyExecutor { sender, args ->
        val speed = args.getOptional("speed").orElse(null) as Double?
        val players = args.playersOrSelf(sender)

        for (player in players) {
            player.runOwned { applySpeed(it, kind, speed) }

            player.sendText {
                appendSuccessPrefix()
                if (speed == null) {
                    success("Deine ${kind.label} wurde zurückgesetzt.")
                } else {
                    success("Deine ${kind.label} wurde auf ")
                    variableValue(speed.toString())
                    success(" gesetzt.")
                }
            }
        }

        sender.sendTargetSummary(players) {
            appendSuccessPrefix()
            success("Du hast die ${kind.label} von ")
            targets(players)
            if (speed == null) {
                success(" zurückgesetzt.")
            } else {
                success(" auf ")
                variableValue(speed.toString())
                success(" gesetzt.")
            }
        }
    }
}

private fun applySpeed(player: Player, kind: SpeedKind, speed: Double?) {
    val value = speed?.let { (it / MAX_SPEED).toFloat().coerceIn(0.0f, 1.0f) }

    if (kind.walk) player.walkSpeed = value ?: DEFAULT_SPEED_WALK
    if (kind.fly) player.flySpeed = value ?: DEFAULT_SPEED_FLY
}
