package dev.slne.surf.core.paper.playtime.command

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandAPICommand
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.longArgument
import dev.jorel.commandapi.kotlindsl.stringArgument
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.api.core.command.args.awaitingOrNull
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.playtime.command.PlaytimeCommands
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.VisibleOfflinePlayerArgument
import dev.slne.surf.core.paper.command.anyExecutorSuspend
import dev.slne.surf.core.paper.command.playerExecutorSuspend
import dev.slne.surf.core.paper.command.reply

private const val PLAYER = "spieler"

/**
 * `/playtime [spieler]` (`/pt`). Other players need [CorePermissions.Playtime.OTHERS].
 */
fun playtimeCommand() = commandAPICommand("playtime") {
    withAliases("pt")
    withPermission(CorePermissions.Playtime.COMMAND_PLAYTIME)
    withOptionalArguments(VisibleOfflinePlayerArgument(PLAYER).withPermission(CorePermissions.Playtime.OTHERS))

    playerExecutorSuspend { player, args ->
        if (args.getOptional(PLAYER).isEmpty) {
            PlaytimeCommands.showOwn(player, player.uniqueId)
        } else {
            player.reply(PlaytimeCommands.showOther(player, args.awaitingOrNull<SurfPlayer?>(PLAYER)))
        }
    }
}

/**
 * The actions of `/surfcore playtime`.
 */
fun playtimeAdminActions() = listOf(
    PaperAdminAction("reload", CorePermissions.Playtime.ADMIN_RELOAD, "Lädt die Playtime-Konfiguration neu") {
        anyExecutor { sender, _ -> sender.reply(PlaytimeCommands.reload()) }
    },

    PaperAdminAction(
        "recalculate",
        CorePermissions.Playtime.ADMIN_RECALCULATE,
        "Berechnet die Login-Streak eines Spielers (ohne Spieler: aller Spieler) neu",
        "[spieler]"
    ) {
        withOptionalArguments(VisibleOfflinePlayerArgument(PLAYER))
        // Recalculating every streak legitimately takes longer than an interactive call may wait.
        anyExecutorSuspend(timeout = null) { sender, args ->
            val all = args.getOptional(PLAYER).isEmpty
            sender.reply(PlaytimeCommands.recalculate(sender, args.awaitingOrNull<SurfPlayer?>(PLAYER), all))
        }
    },

    PaperAdminAction(
        "pause",
        CorePermissions.Playtime.ADMIN_PAUSE,
        "Verwaltet Streak-Pausen: create <von> <bis>, delete <id>, list",
        "<create|delete|list>"
    ) {
        subcommand("create") {
            stringArgument("von")
            stringArgument("bis")
            anyExecutorSuspend { sender, args ->
                val von: String by args
                val bis: String by args
                sender.reply(PlaytimeCommands.createPause(sender, von, bis))
            }
        }

        subcommand("delete") {
            longArgument("id")
            anyExecutorSuspend { sender, args ->
                val id: Long by args
                sender.reply(PlaytimeCommands.deletePause(sender, id))
            }
        }

        subcommand("list") {
            anyExecutorSuspend { sender, _ -> sender.reply(PlaytimeCommands.listPauses(sender)) }
        }
    },
)
