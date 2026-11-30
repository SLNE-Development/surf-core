package dev.slne.surf.core.paper.network

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.slne.surf.core.api.paper.util.asPlayerViewer
import dev.slne.surf.core.core.common.network.NetworkListCommandHandler
import dev.slne.surf.core.core.common.permission.CorePermissions

fun networkListCommand() = commandTree("nlist") {
    withPermission(CorePermissions.Network.COMMAND_NETWORK_LIST)
    anyExecutor { executor, _ ->
        NetworkListCommandHandler.send(executor, executor.asPlayerViewer())
    }
}
