package dev.slne.surf.core.paper.server

import dev.slne.surf.core.core.common.server.remote.RemoteRequestAuth
import com.github.shynixn.mccoroutine.folia.globalRegionDispatcher
import com.google.auto.service.AutoService
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.common.server.remote.RemoteCommandExecutor
import dev.slne.surf.core.paper.plugin
import kotlinx.coroutines.withContext
import org.bukkit.Bukkit
import dev.slne.surf.core.api.SurfCoreApi

@AutoService(RemoteCommandExecutor::class)
class PaperRemoteCommandListener : RemoteCommandExecutor {
    override suspend fun executeCommand(
        commonSurfServer: CommonSurfServer,
        command: String
    ): Boolean? {
        // Kind and name are the identity (and what the request's signature covers); servers cloned
        // from one template may share the config uuid, and a proxy may share a backend's name.
        if (RemoteRequestAuth.target(commonSurfServer) != RemoteRequestAuth.target(SurfCoreApi.currentServer())) {
            return null
        }

        return withContext(plugin.globalRegionDispatcher) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command)
        }
    }
}