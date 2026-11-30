package dev.slne.surf.core.velocity.server

import com.google.auto.service.AutoService
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.core.common.server.remote.RemoteCommandExecutor
import dev.slne.surf.core.velocity.core.plugin
import dev.slne.surf.core.velocity.core.proxy
import kotlinx.coroutines.future.await

@AutoService(RemoteCommandExecutor::class)
class VelocityRemoteCommandListener : RemoteCommandExecutor {
    override suspend fun executeCommand(
        commonSurfServer: CommonSurfServer,
        command: String
    ): Boolean? {
        if (commonSurfServer.uuid != SurfProxyServer.current().uuid) {
            return null
        }

        return plugin.proxy.commandManager.executeAsync(proxy.consoleCommandSource, command).await()
    }
}