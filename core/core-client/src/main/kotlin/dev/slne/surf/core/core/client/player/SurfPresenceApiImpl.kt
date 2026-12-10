package dev.slne.surf.core.core.common.player

import com.google.auto.service.AutoService
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.player.SurfPresenceApi
import dev.slne.surf.core.api.player.SurfTeleportResult
import dev.slne.surf.core.core.client.network.PlayerTeleportService
import dev.slne.surf.core.core.client.player.LocalPlayers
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

    /**
     * Delivered here if the player is connected to this server or proxy (PSE-10: also on a
     * standalone server, where no proxy would deliver it), otherwise published for the proxy the
     * player is connected through.
     */
    override fun sendText(uuid: UUID, text: Component) {
        val local = LocalPlayers.INSTANCE.audience(uuid)
        if (local != null) {
            local.sendMessage(text)
            return
        }
        CoreInstance.redisApi.publishEvent(SurfPlayerMessageRedisEvent(uuid, text))
    }

    override suspend fun send(uuid: UUID, server: SurfServer) = PlayerTransferService.send(uuid, server)
    override suspend fun send(uuid: UUID, proxy: SurfProxyServer) = PlayerTransferService.send(uuid, proxy)

    override suspend fun teleport(uuid: UUID, target: UUID): SurfTeleportResult =
        PlayerTeleportService.teleport(SurfPlayer(uuid), SurfPlayer(target))
}
