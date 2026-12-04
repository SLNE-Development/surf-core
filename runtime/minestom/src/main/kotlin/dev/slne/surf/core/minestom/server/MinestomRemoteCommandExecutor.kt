package dev.slne.surf.core.minestom.server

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
        // The name is the identity; servers cloned from one template may share the config uuid.
        if (commonSurfServer.name != SurfCoreApi.currentServer().name) {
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
