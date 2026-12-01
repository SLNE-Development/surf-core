package dev.slne.surf.core.paper.server

import com.google.auto.service.AutoService
import dev.slne.surf.api.paper.util.forEachPlayer
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.player.ConnectionMessages
import dev.slne.surf.core.core.common.server.remote.ServerShutdownHandler
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit

@AutoService(ServerShutdownHandler::class)
class PaperShutdownHandler : ServerShutdownHandler {
    override fun shutdown(commonSurfServer: CommonSurfServer, reason: Component?): Boolean? {
        if (commonSurfServer.uuid != SurfServer.current().uuid) {
            return null
        }

        forEachPlayer { player ->
            player.kick(ConnectionMessages.serverShutdown(player.language(), reason))
        }

        Bukkit.shutdown()
        return true
    }
}
