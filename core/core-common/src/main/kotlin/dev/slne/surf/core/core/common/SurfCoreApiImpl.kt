package dev.slne.surf.core.core.common

import dev.slne.surf.api.core.util.mutableObjectSetOf
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.api.server.state.SurfServerState
import dev.slne.surf.core.core.common.player.PlayerSessionService
import dev.slne.surf.core.core.common.server.SurfServerService
import it.unimi.dsi.fastutil.objects.ObjectSet
import java.util.UUID

abstract class SurfCoreApiImpl : SurfCoreApi {
    override fun onlinePlayer(name: String): SurfPlayer? =
        PlayerSessionService.findByName(name)?.let { SurfPlayer(it.uuid) }

    override fun onlinePlayers(): List<SurfPlayer> =
        PlayerSessionService.sessions.map { SurfPlayer(it.uuid) }

    // The own entry is kept locally (SurfServerService.ownServer), so these work even while Redis
    // lost the registry (PSE-12).
    override fun currentServerOrNull(): SurfServer? = SurfServerService.getServerByName(currentServerName())
        ?: SurfServerService.ownServer as? SurfServer

    override fun currentProxyOrNull(): SurfProxyServer? = SurfServerService.getProxyServerByName(currentServerName())
        ?: SurfServerService.ownServer as? SurfProxyServer

    override fun server(name: String): SurfServer? = SurfServerService.getServerByName(name)
    override fun proxy(name: String): SurfProxyServer? = SurfServerService.getProxyServerByName(name)
    override fun commonServer(uuid: UUID): CommonSurfServer? = SurfServerService.getServerByUuid(uuid)

    override fun servers(): Set<SurfServer> = SurfServerService.servers.toSet()
    override fun proxies(): Set<SurfProxyServer> = SurfServerService.proxyServers.toSet()
    override fun serversIn(category: String): Set<SurfServer> = SurfServerService.getServerByCategory(category).toSet()
    override fun proxiesIn(category: String): Set<SurfProxyServer> =
        SurfServerService.getProxyServerByCategory(category).toSet()

    override fun serverWithLeastPlayers(category: String): SurfServer? {
        val counts = PlayerSessionService.countsByServer()
        return SurfServerService.getServerByCategory(category)
            .filter { it.state == SurfServerState.RUNNING }
            .minByOrNull { counts.getInt(it.name) }
    }
}
