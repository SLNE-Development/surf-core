package dev.slne.surf.core.paper.server

import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.common.server.SurfServerService
import dev.slne.surf.core.core.common.server.redis.SurfServerChangeMaxPlayersRedisEvent
import dev.slne.surf.redis.event.OnRedisEvent
import org.bukkit.Bukkit

object PaperRedisListener {
    @OnRedisEvent
    fun onMaxPlayerChange(event: SurfServerChangeMaxPlayersRedisEvent) {
        if (event.server.name == SurfServer.current().name) {
            Bukkit.setMaxPlayers(event.maxPlayers)

            SurfServerService.addServer(
                SurfServer.current().copy(
                    maxPlayers = event.maxPlayers
                )
            )
        }
    }
}