package dev.slne.surf.core.paper.vanish.command

import dev.jorel.commandapi.kotlindsl.commandAPICommand
import dev.jorel.commandapi.kotlindsl.playerExecutor
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.api.core.font.toSmallCaps
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.anyExecutorSuspend
import dev.slne.surf.core.paper.vanish.config.reloadVanishConfig
import dev.slne.surf.core.paper.vanish.service.VanishService
import dev.slne.surf.core.paper.vanish.util.isVanished
import kotlin.system.measureTimeMillis

/**
 * `/vanish` toggles vanish, `/vanish spectate` the spectate mode.
 */
fun vanishCommand() = commandAPICommand("vanish") {
    withPermission(CorePermissions.Vanish.TEAM_VANISH)

    playerExecutor { player, _ ->
        if (player.isVanished) {
            VanishService.reappear(player)
            player.sendText {
                appendSuccessPrefix()
                success("Du bist nun sichtbar.")
            }
            return@playerExecutor
        }

        VanishService.vanish(player)
        player.sendText {
            appendSuccessPrefix()
            success("Du bist nun unsichtbar.")
            appendNewline()
            appendInfoPrefix()
            spacer("Mit /vanish spectate kannst du anderen Spielern zuschauen.".toSmallCaps())
        }
    }

    subcommand("spectate") {
        playerExecutor { player, _ ->
            if (VanishService.isSpectating(player.uniqueId)) {
                VanishService.stopSpectateMode(player)
                player.sendText {
                    appendSuccessPrefix()
                    success("Du schaust nun niemandem mehr zu.")
                }
            } else {
                VanishService.startSpectateMode(player)
                player.sendText {
                    appendSuccessPrefix()
                    success("Du bist nun im Zuschauermodus.")
                }
            }
        }
    }
}

/**
 * The actions of `/surfcore vanish`.
 */
fun vanishAdminActions() = listOf(
    PaperAdminAction("reload", CorePermissions.Vanish.ADMIN_RELOAD, "Lädt die Vanish-Konfiguration neu") {
        anyExecutorSuspend { sender, _ ->
            val millis = measureTimeMillis { reloadVanishConfig() }
            sender.sendMessage(CommandMessages.configReloaded("vanish", millis))
        }
    },
)
