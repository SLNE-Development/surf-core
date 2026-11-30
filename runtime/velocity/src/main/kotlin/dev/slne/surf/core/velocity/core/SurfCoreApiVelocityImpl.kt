package dev.slne.surf.core.velocity.core

import com.google.auto.service.AutoService
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.api.server.connection.SurfServerConnectResult
import dev.slne.surf.core.core.client.SurfCoreApiClientImpl
import dev.slne.surf.core.velocity.plugin
import dev.slne.surf.core.velocity.transfer.connectAwaiting
import kotlin.jvm.optionals.getOrNull
import net.kyori.adventure.util.Services

@AutoService(SurfCoreApi::class)
class SurfCoreApiVelocityImpl : SurfCoreApiClientImpl(), Services.Fallback {
    override fun getCurrentServerName() = surfServerConfig.serverName
    override fun getCurrentServerCategory() = surfServerConfig.serverCategory
    override fun getCurrentServerDisplayName() = surfServerConfig.serverDisplayName

    override suspend fun sendPlayerAwaiting(
        surfPlayer: SurfPlayer,
        surfServer: SurfServer
    ): SurfServerConnectResult {
        val player = plugin.proxy.getPlayer(surfPlayer.uuid).getOrNull()
        if (player == null) {
            return super.sendPlayerAwaiting(surfPlayer, surfServer)
        } else {
            val velocityServer = plugin.proxy.getServer(surfServer.name).getOrNull()
                ?: return SurfServerConnectResult(
                    SurfServerConnectResult.Status.SERVER_NOT_FOUND,
                    null
                )

            return player.connectAwaiting(velocityServer)
        }
    }
}