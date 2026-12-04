package dev.slne.surf.core.paper.server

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
        if (commonSurfServer.uuid != SurfCoreApi.currentServer().uuid) {
            return null
        }

        return withContext(plugin.globalRegionDispatcher) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command)
        }
    }
}