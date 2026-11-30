package dev.slne.surf.core.paper.server

import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.common.server.SurfServerService
import dev.slne.surf.core.paper.core.plugin
import io.papermc.paper.threadedregions.scheduler.ScheduledTask
import java.util.concurrent.TimeUnit
import org.bukkit.Bukkit

val surfServerInformationSyncTask = SurfServerInformationSyncTask()

class SurfServerInformationSyncTask {
    @Volatile
    lateinit var task: ScheduledTask

    @Volatile
    private var latestMaxPlayers: Int = Bukkit.getMaxPlayers()

    fun start() {
        task = Bukkit.getAsyncScheduler().runAtFixedRate(plugin, {
            val currentMaxPlayers = Bukkit.getMaxPlayers()

            if (currentMaxPlayers != latestMaxPlayers) {
                latestMaxPlayers = currentMaxPlayers

                SurfServerService.addServer(
                    SurfServer.current().copy(
                        maxPlayers = currentMaxPlayers
                    )
                )
            }
        }, 0L, 1L, TimeUnit.SECONDS)
    }

    fun stop() {
        if (::task.isInitialized && !task.isCancelled) {
            task.cancel()
        }
    }
}