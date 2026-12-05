package dev.slne.surf.core.paper.event

import dev.slne.surf.api.core.event.SurfEventHandler
import dev.slne.surf.core.api.server.event.SurfServerOnlineEvent
import dev.slne.surf.core.api.server.event.SurfServerStartEvent
import dev.slne.surf.core.api.server.event.SurfServerStoppingEvent
import dev.slne.surf.core.core.client.event.SurfServerNotificationService
import dev.slne.surf.core.core.common.permission.CorePermissions
import org.bukkit.Bukkit

object SurfServerEventListener {
    @SurfEventHandler
    fun onServerStart(event: SurfServerStartEvent) {
        SurfServerNotificationService.starting(notifyPlayers(), event.serverName)

        // The per-server node (surf.core.server.<name>), known only at runtime.
        CorePermissions.create("surf.core.server.${event.serverName}")
    }

    @SurfEventHandler
    fun onServerOnline(event: SurfServerOnlineEvent) {
        SurfServerNotificationService.online(notifyPlayers(), event.serverName)
    }

    @SurfEventHandler
    fun onServerStop(event: SurfServerStoppingEvent) {
        SurfServerNotificationService.stopping(notifyPlayers(), event.serverName)
    }

    private fun notifyPlayers() = Bukkit.getOnlinePlayers().filter { it.hasPermission(CorePermissions.Server.NOTIFY) }
}
