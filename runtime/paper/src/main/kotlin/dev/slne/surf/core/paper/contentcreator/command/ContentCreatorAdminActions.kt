package dev.slne.surf.core.paper.contentcreator.command

import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.core.api.contentcreator.platform.PlatformState
import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.client.contentcreator.command.LiveStateDebugCommand
import dev.slne.surf.core.core.client.contentcreator.config.reloadContentCreatorConfig
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.anyExecutorSuspend
import dev.slne.surf.core.paper.command.playerExecutorSuspend
import kotlin.system.measureTimeMillis

/**
 * The actions of `/surfcore contentcreator`.
 */
fun contentCreatorAdminActions() = listOf(
    PaperAdminAction("reload", CorePermissions.ContentCreator.ADMIN_RELOAD, "Lädt die Content-Creator-Konfiguration neu") {
        anyExecutorSuspend { sender, _ ->
            val millis = measureTimeMillis { reloadContentCreatorConfig() }
            sender.sendMessage(CommandMessages.configReloaded("contentcreator", millis))
        }
    },

    PaperAdminAction(
        "debug",
        CorePermissions.ContentCreator.ADMIN_DEBUG,
        "Setzt deinen eigenen Twitch-Live-Status zum Testen",
        "<live|offline>"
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
