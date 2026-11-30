package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.playerExecutor
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.paper.essentials.service.lastLocationService
import dev.slne.surf.core.paper.essentials.util.permission.EssentialsPermissionRegistry

fun backCommand() = commandTree("back") {
    withPermission(EssentialsPermissionRegistry.BACK_COMMAND)
    playerExecutor { player, _ ->
        val lastLocation = lastLocationService.getLatestLocation(player.uniqueId) ?: run {
            player.sendText {
                appendErrorPrefix()
                error("Du besitzt keinen letzten Standort.")
            }
            return@playerExecutor
        }

        player.sendText {
            appendInfoPrefix()
            info("Du wirst zu deinem letzten Standort teleportiert...")
        }

        player.teleportAsync(lastLocation).thenRun {
            player.sendText {
                appendSuccessPrefix()
                success("Du wurdest zu deinem letzten Standort teleportiert.")
            }
        }
    }
}