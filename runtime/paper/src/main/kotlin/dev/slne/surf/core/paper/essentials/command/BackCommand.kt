package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.playerExecutor
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.service.lastLocationService

fun backCommand() = commandTree("back") {
    withPermission(CorePermissions.Essentials.BACK_COMMAND)
    playerExecutor { player, _ ->
        val lastLocation = lastLocationService.getLatestLocation(player.uniqueId) ?: run {
            player.sendTranslated("essentials.back.no-location")
            return@playerExecutor
        }

        player.sendTranslated("essentials.back.teleporting")

        player.teleportAsync(lastLocation).thenRun {
            player.sendTranslated("essentials.back.teleported")
        }
    }
}
