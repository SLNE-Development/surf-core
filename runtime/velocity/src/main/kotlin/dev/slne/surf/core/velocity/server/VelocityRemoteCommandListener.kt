package dev.slne.surf.core.velocity.server

import com.google.auto.service.AutoService
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.core.common.server.remote.RemoteCommandExecutor
import dev.slne.surf.core.velocity.core.proxy
import dev.slne.surf.core.velocity.plugin
import kotlinx.coroutines.future.await
import dev.slne.surf.core.api.SurfCoreApi

@AutoService(RemoteCommandExecutor::class)
class VelocityRemoteCommandListener : RemoteCommandExecutor {
    override suspend fun executeCommand(
        commonSurfServer: CommonSurfServer,
        command: String
    ): Boolean? {
        // The name is the identity; servers cloned from one template may share the config uuid.
        if (commonSurfServer.name != SurfCoreApi.currentProxy().name) {
            return null
        }

        return plugin.proxy.commandManager.executeAsync(proxy.consoleCommandSource, command).await()
    }
}