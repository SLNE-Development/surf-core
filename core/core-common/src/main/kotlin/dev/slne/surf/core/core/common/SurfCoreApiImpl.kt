package dev.slne.surf.core.core.common

import dev.slne.surf.api.core.util.mutableObjectSetOf
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.event.SurfEvent
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.common.event.SurfEventBus
import dev.slne.surf.core.core.common.player.PlayerSessionService
import dev.slne.surf.core.core.common.server.SurfServerService
import it.unimi.dsi.fastutil.objects.ObjectSet
import kotlin.reflect.KClass

abstract class SurfCoreApiImpl : SurfCoreApi {
    override fun onlinePlayer(name: String): SurfPlayer? =
        PlayerSessionService.findByName(name)?.let { SurfPlayer(it.uuid) }

    override fun onlinePlayers(): List<SurfPlayer> =
        PlayerSessionService.sessions.map { SurfPlayer(it.uuid) }

    override fun getCurrentServer() = SurfServerService.getServerByName(getCurrentServerName())
        ?: error("Current server ${getCurrentServerName()} not found! Are you sure you're running on a backend server?")

    override fun getCurrentProxy() = SurfServerService.getProxyServerByName(getCurrentServerName())
        ?: error("Current proxy ${getCurrentServerName()} not found! Are you sure you're running on a proxy server?")

    override fun getServerByName(name: String) = SurfServerService.getServerByName(name)
    override fun getCommonServerByName(name: String) =
        SurfServerService.getServerByName(name) ?: SurfServerService.getProxyServerByName(name)

    override fun getCommonServers(): ObjectSet<CommonSurfServer> {
        val commonServers = mutableObjectSetOf<CommonSurfServer>()
        commonServers.addAll(SurfServerService.servers)
        commonServers.addAll(SurfServerService.proxyServers)
        return commonServers
    }

    override fun getProxyServerByName(name: String) = SurfServerService.getProxyServerByName(name)
    override fun getServerByCategory(category: String) =
        SurfServerService.getServerByCategory(category)

    override fun getServerWithLeastPlayers(category: String): SurfServer? {
        val counts = PlayerSessionService.countsByServer()
        return SurfServerService.getServerByCategory(category)
            .minByOrNull { counts.getInt(it.name) }
    }

    override fun getServers() = SurfServerService.servers
    override fun getProxies() = SurfServerService.proxyServers

    override fun subscribe(eventClass: KClass<out SurfEvent>, handler: (SurfEvent) -> Unit) =
        SurfEventBus.subscribe(eventClass, handler)

    override fun registerListener(listener: Any) = SurfEventBus.registerListener(listener)
    override fun fireEvent(event: SurfEvent) = SurfEventBus.fire(event)
}
