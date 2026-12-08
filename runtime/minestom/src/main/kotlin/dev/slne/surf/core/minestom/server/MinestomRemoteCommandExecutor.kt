package dev.slne.surf.core.minestom.server

import dev.slne.surf.core.core.common.server.remote.RemoteRequestAuth
import com.google.auto.service.AutoService
import dev.slne.surf.api.minestom.coroutine.MinestomDispatchers
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.common.server.remote.RemoteCommandExecutor
import kotlinx.coroutines.withContext
import net.minestom.server.MinecraftServer
import dev.slne.surf.core.api.SurfCoreApi

@AutoService(RemoteCommandExecutor::class)
class MinestomRemoteCommandExecutor : RemoteCommandExecutor {
    override suspend fun executeCommand(
        commonSurfServer: CommonSurfServer,
        command: String,
    ): Boolean? {
        // Kind and name are the identity (and what the request's signature covers); servers cloned
        // from one template may share the config uuid, and a proxy may share a backend's name.
        if (RemoteRequestAuth.target(commonSurfServer) != RemoteRequestAuth.target(SurfCoreApi.currentServer())) {
            return null
        }

        return withContext(MinestomDispatchers.Main) {
            MinecraftServer.getCommandManager().execute(
                MinecraftServer.getCommandManager().consoleSender,
                command,
            )
            true
        }
    }
}
