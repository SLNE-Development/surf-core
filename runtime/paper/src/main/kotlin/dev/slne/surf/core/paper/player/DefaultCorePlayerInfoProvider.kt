package dev.slne.surf.core.paper.player

import dev.slne.surf.core.api.paper.CorePlayerInfoProvider
import dev.slne.surf.core.api.server.SurfServer
import java.util.*
import org.bukkit.Bukkit
import org.bukkit.World

object DefaultCorePlayerInfoProvider : CorePlayerInfoProvider {
    override fun createServerInfo(playerUuid: UUID): CorePlayerInfoProvider.ServerInfo? {
        val player = Bukkit.getPlayer(playerUuid) ?: return null

        return CorePlayerInfoProvider.ServerInfo(
            serverName = SurfServer.current().name,
            serverDisplayName = SurfServer.current().displayName,
            serverRegion = when (player.world.environment) {
                World.Environment.NETHER -> "Nether"
                World.Environment.THE_END -> "End"
                else -> "Overworld"
            }
        )
    }
}