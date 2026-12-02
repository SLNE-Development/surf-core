package dev.slne.surf.core.minestom.playtime.command

import dev.slne.surf.api.minestom.command.dsl.commandAPICommand
import dev.slne.surf.api.minestom.command.dsl.longArgument
import dev.slne.surf.api.minestom.command.dsl.stringArgument
import dev.slne.surf.api.minestom.command.dsl.subcommand
import dev.slne.surf.api.minestom.command.executor.CommandArguments
import dev.slne.surf.core.api.minestom.command.argument.OfflinePlayerArgument
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.playtime.command.PlaytimeCommands
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.command.MinestomAdminAction
import dev.slne.surf.core.minestom.command.anyExecutorSuspend
import dev.slne.surf.core.minestom.command.playerExecutorSuspend
import dev.slne.surf.core.minestom.command.reply
import kotlinx.coroutines.Deferred

private const val PLAYER = "player"

private suspend fun CommandArguments.optionalPlayer(): SurfPlayer? =
    if (PLAYER in this) get<Deferred<SurfPlayer?>>(PLAYER).await() else null

/**
 * `/playtime [player]` (`/pt`). Other players need [CorePermissions.Playtime.OTHERS].
 */
fun playtimeCommand() = commandAPICommand("playtime") {
    withAliases("pt")
    withPermission(CorePermissions.Playtime.COMMAND_PLAYTIME)
    withOptionalArguments(OfflinePlayerArgument(PLAYER).withPermission(CorePermissions.Playtime.OTHERS))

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
    MinestomAdminAction("reload", CorePermissions.Playtime.ADMIN_RELOAD, "playtime.admin.help.reload") {
        anyExecutorSuspend { sender, _ -> sender.reply(PlaytimeCommands.reload(sender)) }
    },

    MinestomAdminAction(
        "recalculate",
        CorePermissions.Playtime.ADMIN_RECALCULATE,
        "playtime.admin.help.recalculate",
        PlaytimeCommands.RECALCULATE_ARGUMENTS
    ) {
        withOptionalArguments(OfflinePlayerArgument(PLAYER))
        // Recalculating every streak legitimately takes longer than an interactive call may wait.
        anyExecutorSuspend(timeout = null) { sender, args ->
            sender.reply(PlaytimeCommands.recalculate(sender, args.optionalPlayer(), all = PLAYER !in args))
        }
    },

    MinestomAdminAction(
        "pause",
        CorePermissions.Playtime.ADMIN_PAUSE,
        "playtime.admin.help.pause",
        PlaytimeCommands.PAUSE_ARGUMENTS
    ) {
        withSubcommand(subcommand("create") {
            stringArgument("from")
            stringArgument("to")
            anyExecutorSuspend { sender, args ->
                val from: String by args
                val to: String by args
                sender.reply(PlaytimeCommands.createPause(sender, from, to))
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
