package dev.slne.surf.core.paper.vanish.command

import dev.jorel.commandapi.kotlindsl.commandAPICommand
import dev.jorel.commandapi.kotlindsl.playerExecutor
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.anyExecutorSuspend
import dev.slne.surf.core.paper.command.failCommand
import dev.slne.surf.core.paper.vanish.config.reloadVanishConfig
import dev.slne.surf.core.paper.vanish.service.VanishService
import dev.slne.surf.core.paper.vanish.util.isVanished
import kotlin.system.measureTimeMillis
import org.bukkit.entity.Player

/**
 * `/vanish` (`/v`) toggles vanish, `/vanish spectate` the spectate mode. Shortcuts of
 * `/surfcore vanish toggle` and `/surfcore vanish spectate`.
 */
fun vanishCommand() = commandAPICommand("vanish") {
    withAliases("v")
    withPermission(CorePermissions.Vanish.TEAM_VANISH)

    playerExecutor { player, _ -> toggleVanish(player) }

    subcommand("spectate") {
        playerExecutor { player, _ -> toggleSpectate(player) }
    }
}

/**
 * The actions of `/surfcore vanish`.
 */
fun vanishAdminActions() = listOf(
    PaperAdminAction("toggle", CorePermissions.Vanish.TEAM_VANISH, "vanish.admin.help.toggle") {
        playerExecutor { player, _ -> toggleVanish(player) }
    },

    PaperAdminAction("spectate", CorePermissions.Vanish.TEAM_VANISH, "vanish.admin.help.spectate") {
        playerExecutor { player, _ -> toggleSpectate(player) }
    },

    PaperAdminAction("reload", CorePermissions.Vanish.ADMIN_RELOAD, "vanish.admin.help.reload") {
        anyExecutorSuspend { sender, _ ->
            var reloaded: Boolean
            val millis = measureTimeMillis { reloaded = reloadVanishConfig() }
            if (!reloaded) failCommand(CommandMessages.configReloadFailed("vanish", language = sender.language()))
            sender.sendMessage(CommandMessages.configReloaded("vanish", millis, sender.language()))
        }
    },
)

private fun toggleVanish(player: Player) {
    if (player.isVanished) {
        VanishService.reappear(player)
        player.sendTranslated("vanish.toggle.visible")
    } else {
        VanishService.vanish(player)
        player.sendTranslated("vanish.toggle.vanished")
    }
}

private fun toggleSpectate(player: Player) {
    if (VanishService.isSpectating(player.uniqueId)) {
        VanishService.stopSpectateMode(player)
        player.sendTranslated("vanish.spectate.stopped")
    } else {
        VanishService.startSpectateMode(player)
        player.sendTranslated("vanish.spectate.started")
    }
}
