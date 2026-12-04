package dev.slne.surf.core.paper.server

import dev.slne.surf.core.core.common.server.remote.RemoteRequestAuth
import com.google.auto.service.AutoService
import dev.slne.surf.api.paper.util.forEachPlayer
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.player.ConnectionMessages
import dev.slne.surf.core.core.common.server.remote.ServerShutdownHandler
import com.github.shynixn.mccoroutine.folia.globalRegionDispatcher
import dev.slne.surf.core.paper.plugin
import kotlinx.coroutines.withContext
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import dev.slne.surf.core.api.SurfCoreApi

@AutoService(ServerShutdownHandler::class)
class PaperShutdownHandler : ServerShutdownHandler {
    override suspend fun shutdown(commonSurfServer: CommonSurfServer, reason: Component?): Boolean? {
        // Kind and name are the identity (and what the request's signature covers); servers cloned
        // from one template may share the config uuid, and a proxy may share a backend's name.
        if (RemoteRequestAuth.target(commonSurfServer) != RemoteRequestAuth.target(SurfCoreApi.currentServer())) {
            return null
        }

        // The request arrives on a surf-redis thread; Paper only kicks from the server thread
        // ("Asynchronous player kick!"), which the global region is on Paper. Bukkit.shutdown()
        // only marks the server as stopping, so the response still goes out afterwards.
        withContext(plugin.globalRegionDispatcher) {
            forEachPlayer { player ->
                player.kick(ConnectionMessages.serverShutdown(player.language(), reason))
            }

            Bukkit.shutdown()
        }
        return true
    }
}
