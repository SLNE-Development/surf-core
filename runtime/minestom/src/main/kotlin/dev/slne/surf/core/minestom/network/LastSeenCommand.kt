package dev.slne.surf.core.minestom.network

import dev.slne.surf.api.minestom.command.dsl.anyExecutorSuspend
import dev.slne.surf.api.minestom.command.dsl.commandTree
import dev.slne.surf.core.api.minestom.command.argument.offlinePlayerArgument
import dev.slne.surf.core.api.minestom.util.asPlayerViewer
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.common.network.LastSeenCommandHandler
import dev.slne.surf.core.core.common.permission.CorePermissions
import kotlinx.coroutines.Deferred

fun lastSeenCommand() = commandTree("lastseen") {
    withPermission(CorePermissions.Network.COMMAND_LAST_SEEN)
    offlinePlayerArgument("player") {
        anyExecutorSuspend { executor, args ->
            val player: Deferred<SurfPlayer?> by args
            LastSeenCommandHandler.send(executor, executor.asPlayerViewer(), player.await())
        }
    }
}
