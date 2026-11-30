package dev.slne.surf.core.minestom.server

import com.google.auto.service.AutoService
import dev.slne.surf.api.minestom.extension.CommandManager
import dev.slne.surf.api.minestom.extension.ConnectionManager
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.common.server.ServerShutdownMessage
import dev.slne.surf.core.core.common.server.remote.ServerShutdownHandler
import net.kyori.adventure.text.Component

@AutoService(ServerShutdownHandler::class)
class MinestomShutdownHandler : ServerShutdownHandler {
    override fun shutdown(commonSurfServer: CommonSurfServer, reason: Component?): Boolean? {
        if (commonSurfServer.uuid != SurfServer.current().uuid) {
            return null
        }

        val message = ServerShutdownMessage.create(reason)
        ConnectionManager.onlinePlayers.forEach { player ->
            player.kick(message)
        }

        CommandManager.executeServerCommand("stop")
        return true
    }
}
