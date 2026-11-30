package dev.slne.surf.core.minestom.playtime.command

import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.commandAPICommand
import dev.slne.surf.api.minestom.command.dsl.longArgument
import dev.slne.surf.api.minestom.command.dsl.stringArgument
import dev.slne.surf.api.minestom.command.dsl.subcommand
import dev.slne.surf.api.minestom.command.executor.CommandArguments
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.playtime.command.PlaytimeCommands
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.command.MinestomAdminAction
import dev.slne.surf.core.minestom.command.VisibleOfflinePlayerArgument
import dev.slne.surf.core.minestom.command.anyExecutorSuspend
import dev.slne.surf.core.minestom.command.playerExecutorSuspend
import dev.slne.surf.core.minestom.command.reply
import kotlinx.coroutines.Deferred

private const val PLAYER = "spieler"

private suspend fun CommandArguments.optionalPlayer(): SurfPlayer? =
    if (PLAYER in this) get<Deferred<SurfPlayer?>>(PLAYER).await() else null

/**
 * `/playtime [spieler]` (`/pt`). Other players need [CorePermissions.Playtime.OTHERS].
 */
fun playtimeCommand() = commandAPICommand("playtime") {
    withAliases("pt")
    withPermission(CorePermissions.Playtime.COMMAND_PLAYTIME)
    withOptionalArguments(VisibleOfflinePlayerArgument(PLAYER).withPermission(CorePermissions.Playtime.OTHERS))

    playerExecutorSuspend { player, args ->
        if (PLAYER !in args) {
            PlaytimeCommands.showOwn(player, player.uuid)
        } else {
            player.reply(PlaytimeCommands.showOther(player, args.optionalPlayer()))
        }
    }
}

/**
 * The actions of `/surfcore playtime`.
 */
fun playtimeAdminActions() = listOf(
    MinestomAdminAction("reload", CorePermissions.Playtime.ADMIN_RELOAD, "Lädt die Playtime-Konfiguration neu") {
        anyExecutor { sender, _ -> sender.reply(PlaytimeCommands.reload()) }
    },

    MinestomAdminAction(
        "recalculate",
        CorePermissions.Playtime.ADMIN_RECALCULATE,
        "Berechnet die Login-Streak eines Spielers (ohne Spieler: aller Spieler) neu",
        "[spieler]"
    ) {
        withOptionalArguments(VisibleOfflinePlayerArgument(PLAYER))
        // Recalculating every streak legitimately takes longer than an interactive call may wait.
        anyExecutorSuspend(timeout = null) { sender, args ->
            sender.reply(PlaytimeCommands.recalculate(sender, args.optionalPlayer(), all = PLAYER !in args))
        }
    },

    MinestomAdminAction(
        "pause",
        CorePermissions.Playtime.ADMIN_PAUSE,
        "Verwaltet Streak-Pausen: create <von> <bis>, delete <id>, list",
        "<create|delete|list>"
    ) {
        withSubcommand(subcommand("create") {
            stringArgument("von")
            stringArgument("bis")
            anyExecutorSuspend { sender, args ->
                val von: String by args
                val bis: String by args
                sender.reply(PlaytimeCommands.createPause(sender, von, bis))
            }
        })

        withSubcommand(subcommand("delete") {
            longArgument("id")
            anyExecutorSuspend { sender, args ->
                val id: Long by args
                sender.reply(PlaytimeCommands.deletePause(sender, id))
            }
        })

        withSubcommand(subcommand("list") {
            anyExecutorSuspend { sender, _ -> sender.reply(PlaytimeCommands.listPauses(sender)) }
        })
    },
)
