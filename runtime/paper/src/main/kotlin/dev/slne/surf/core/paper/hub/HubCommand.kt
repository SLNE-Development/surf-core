package dev.slne.surf.core.paper.hub

import com.github.shynixn.mccoroutine.folia.launch
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.playerExecutor
import dev.slne.surf.core.api.paper.util.surfPlayer
import dev.slne.surf.core.core.common.hub.HubCommandHandler
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.plugin

fun hubCommand() = commandTree("hub") {
    withAliases("lobby", "l")
    withPermission(CorePermissions.Hub.COMMAND_HUB)

    playerExecutor { player, _ ->
        plugin.launch {
            HubCommandHandler.sendToHub(player, player.surfPlayer)
        }
    }
}
