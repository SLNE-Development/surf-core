package dev.slne.surf.core.velocity.server

import dev.slne.surf.core.core.common.server.remote.RemoteRequestAuth
import com.google.auto.service.AutoService
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.core.common.server.remote.ServerShutdownHandler
import dev.slne.surf.core.velocity.plugin
import net.kyori.adventure.text.Component
import dev.slne.surf.core.api.SurfCoreApi

@AutoService(ServerShutdownHandler::class)
class VelocityShutdownHandler : ServerShutdownHandler {
    override suspend fun shutdown(commonSurfServer: CommonSurfServer, reason: Component?): Boolean? {
        // Kind and name are the identity (and what the request's signature covers); servers cloned
        // from one template may share the config uuid, and a proxy may share a backend's name.
        if (RemoteRequestAuth.target(commonSurfServer) != RemoteRequestAuth.target(SurfCoreApi.currentProxy())) {
            return null
        }

        val shutdownThread = Thread {
            try {
                Thread.sleep(100)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }

            plugin.proxy.shutdown(reason)
        }
        shutdownThread.isDaemon = false
        shutdownThread.start()
        return true
    }
}