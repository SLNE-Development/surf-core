package dev.slne.surf.core.paper.contentcreator.command

import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.core.api.contentcreator.platform.PlatformState
import dev.slne.surf.core.core.client.contentcreator.command.ContentCreatorAdminCommands
import dev.slne.surf.core.core.client.contentcreator.command.LiveStateDebugCommand
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.anyExecutorSuspend
import dev.slne.surf.core.paper.command.playerExecutorSuspend

/**
 * The actions of `/surfcore contentcreator`.
 */
fun contentCreatorAdminActions() = listOf(
    PaperAdminAction(
        "reload",
        CorePermissions.ContentCreator.ADMIN_RELOAD,
        ContentCreatorAdminCommands.RELOAD_DESCRIPTION
    ) {
        anyExecutorSuspend { sender, _ ->
            sender.sendMessage(ContentCreatorAdminCommands.reload(sender.language()))
        }
    },

    PaperAdminAction(
        "debug",
        CorePermissions.ContentCreator.ADMIN_DEBUG,
        ContentCreatorAdminCommands.DEBUG_DESCRIPTION,
        ContentCreatorAdminCommands.DEBUG_ARGUMENTS
    ) {
        subcommand("live") {
            playerExecutorSuspend { player, _ ->
                LiveStateDebugCommand.setTwitchState(player, player.uniqueId, PlatformState.ONLINE)
            }
        }
        subcommand("offline") {
            playerExecutorSuspend { player, _ ->
                LiveStateDebugCommand.setTwitchState(player, player.uniqueId, PlatformState.OFFLINE)
            }
        }
    },
)
