package dev.slne.surf.core.core.common.player

import com.google.auto.service.AutoService
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.player.SurfPresenceApi
import dev.slne.surf.core.api.player.SurfTeleportResult
import dev.slne.surf.core.core.client.network.PlayerTeleportService
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.common.CoreInstance
import dev.slne.surf.core.core.common.player.redis.SurfPlayerMessageRedisEvent
import dev.slne.surf.core.core.common.transfer.PlayerTransferService
import java.util.*
import net.kyori.adventure.text.Component

@AutoService(SurfPresenceApi::class)
class SurfPresenceApiImpl : SurfPresenceApi {
    override fun isOnline(uuid: UUID) = PlayerSessionService.find(uuid) != null
    override fun name(uuid: UUID) = PlayerSessionService.find(uuid)?.name
    override fun currentServerName(uuid: UUID) = PlayerSessionService.find(uuid)?.currentServerName
    override fun currentProxyName(uuid: UUID) = PlayerSessionService.find(uuid)?.currentProxyName
    override fun connectedSince(uuid: UUID) = PlayerSessionService.find(uuid)?.connectedSince

    override fun sendText(uuid: UUID, text: Component) {
        CoreInstance.redisApi.publishEvent(SurfPlayerMessageRedisEvent(uuid, text))
    }

    override suspend fun send(uuid: UUID, server: SurfServer) = PlayerTransferService.send(uuid, server)
    override suspend fun send(uuid: UUID, proxy: SurfProxyServer) = PlayerTransferService.send(uuid, proxy)

    override suspend fun teleport(uuid: UUID, target: UUID): SurfTeleportResult =
        PlayerTeleportService.teleport(SurfPlayer(uuid), SurfPlayer(target))
}
