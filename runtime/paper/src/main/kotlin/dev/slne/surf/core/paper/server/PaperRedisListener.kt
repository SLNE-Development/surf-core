package dev.slne.surf.core.paper.server

import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.common.server.SurfServerService
import dev.slne.surf.core.core.common.server.redis.SurfServerChangeMaxPlayersRedisEvent
import dev.slne.surf.redis.event.OnRedisEvent
import org.bukkit.Bukkit
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.core.common.server.SurfServerData

object PaperRedisListener {
    @OnRedisEvent
    fun onMaxPlayerChange(event: SurfServerChangeMaxPlayersRedisEvent) {
        if (event.server.name == SurfCoreApi.currentServer().name) {
            Bukkit.setMaxPlayers(event.maxPlayers)

            SurfServerService.updateOwn { (it as SurfServerData).copy(maxPlayers = event.maxPlayers) }
        }
    }
}