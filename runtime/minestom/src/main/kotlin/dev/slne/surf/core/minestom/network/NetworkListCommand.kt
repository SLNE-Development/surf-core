package dev.slne.surf.core.minestom.network

import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.commandTree
import dev.slne.surf.core.api.minestom.util.asPlayerViewer
import dev.slne.surf.core.core.common.network.NetworkListCommandHandler
import dev.slne.surf.core.core.common.permission.CorePermissions

fun networkListCommand() = commandTree("nlist") {
    withPermission(CorePermissions.Network.COMMAND_NETWORK_LIST)
    anyExecutor { executor, _ ->
        NetworkListCommandHandler.send(executor, executor.asPlayerViewer())
    }
}
