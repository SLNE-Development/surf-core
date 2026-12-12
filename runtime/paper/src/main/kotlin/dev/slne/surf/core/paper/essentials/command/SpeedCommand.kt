package dev.slne.surf.core.paper.essentials.command

import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentManyPlayers
import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.doubleArgument
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

private const val DEFAULT_SPEED_FLY = 0.1f
private const val DEFAULT_SPEED_WALK = 0.2f
private const val MAX_SPEED = 10.0

/** Which speed a branch of `/surfcore essentials speed` changes; [labelKey] names it in a text. */
private enum class SpeedKind(val labelKey: String, val walk: Boolean, val fly: Boolean) {
    BOTH("essentials.speed.label-both", walk = true, fly = true),
    WALK("essentials.speed.label-walk", walk = true, fly = false),
    FLY("essentials.speed.label-fly", walk = false, fly = true),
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
    "essentials.admin.help.speed",
    "both|walk|fly [speed] [players]",
    // top level only, as in the former surf-essentials: `/speed` resets both, `/speed <speed> [players]` sets both
    shortcutForms = listOf({ configureSpeed(SpeedKind.BOTH) }),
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
    visibleEntitySelectorArgumentManyPlayers("players", allowEmpty = false, optional = true) {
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

            player.sendTranslated(
                if (speed == null) "essentials.speed.reset" else "essentials.speed.set",
                "kind" to kind.label(player),
                "speed" to speed,
            )
        }

        sender.sendTargetSummary(
            players,
            if (speed == null) "essentials.speed.summary-reset" else "essentials.speed.summary-set",
            "kind" to kind.label(sender),
            "speed" to speed,
        )
    }
}

/** The name of this speed in the language of [receiver], to insert into a text. */
private fun SpeedKind.label(receiver: CommandSender): String =
    SurfTranslations.translator.raw(labelKey, receiver.language())

private fun applySpeed(player: Player, kind: SpeedKind, speed: Double?) {
    val value = speed?.let { (it / MAX_SPEED).toFloat().coerceIn(0.0f, 1.0f) }

    if (kind.walk) player.walkSpeed = value ?: DEFAULT_SPEED_WALK
    if (kind.fly) player.flySpeed = value ?: DEFAULT_SPEED_FLY
}
