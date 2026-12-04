package dev.slne.surf.core.velocity.server

import dev.slne.surf.core.core.common.server.remote.RemoteRequestAuth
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
        // Kind and name are the identity (and what the request's signature covers); servers cloned
        // from one template may share the config uuid, and a proxy may share a backend's name.
        if (RemoteRequestAuth.target(commonSurfServer) != RemoteRequestAuth.target(SurfCoreApi.currentProxy())) {
            return null
        }

        return plugin.proxy.commandManager.executeAsync(proxy.consoleCommandSource, command).await()
    }
}