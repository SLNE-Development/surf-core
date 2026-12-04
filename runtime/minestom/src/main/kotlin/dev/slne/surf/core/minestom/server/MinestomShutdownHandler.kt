package dev.slne.surf.core.minestom.server

import com.google.auto.service.AutoService
import dev.slne.surf.api.minestom.extension.CommandManager
import dev.slne.surf.api.minestom.extension.ConnectionManager
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.player.ConnectionMessages
import dev.slne.surf.core.core.common.server.remote.ServerShutdownHandler
import dev.slne.surf.api.minestom.coroutine.MinestomDispatchers
import kotlinx.coroutines.withContext
import net.kyori.adventure.text.Component
import dev.slne.surf.core.api.SurfCoreApi

@AutoService(ServerShutdownHandler::class)
class MinestomShutdownHandler : ServerShutdownHandler {
    override suspend fun shutdown(commonSurfServer: CommonSurfServer, reason: Component?): Boolean? {
        // The name is the identity; servers cloned from one template may share the config uuid.
        if (commonSurfServer.name != SurfCoreApi.currentServer().name) {
            return null
        }

        // The request arrives on a surf-redis thread; kick and stop from the server thread, as
        // the remote command executor does.
        withContext(MinestomDispatchers.Main) {
            ConnectionManager.onlinePlayers.forEach { player ->
                player.kick(ConnectionMessages.serverShutdown(player.language(), reason))
            }

            CommandManager.executeServerCommand("stop")
        }
        return true
    }
}
