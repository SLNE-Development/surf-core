package dev.slne.surf.core.minestom.server

import dev.slne.surf.api.minestom.player.PlayerLimit
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.common.server.SurfServerService
import dev.slne.surf.core.core.common.server.redis.SurfServerChangeMaxPlayersRedisEvent
import dev.slne.surf.redis.event.OnRedisEvent
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.core.common.server.SurfServerData

object MinestomRedisListener {
    @OnRedisEvent
    fun onMaxPlayerChange(event: SurfServerChangeMaxPlayersRedisEvent) {
        if (event.server.name != SurfCoreApi.currentServer().name) {
            return
        }

        if (event.maxPlayers <= 0) {
            return
        }

        PlayerLimit.maxPlayers = event.maxPlayers

        SurfServerService.updateOwn { (it as SurfServerData).copy(maxPlayers = event.maxPlayers) }
    }
}
