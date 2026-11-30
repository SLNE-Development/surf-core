package dev.slne.surf.core.paper.transfer

import dev.slne.surf.core.api.paper.util.bukkitPlayer
import dev.slne.surf.core.core.common.network.NetworkTeleportCommandHandler
import dev.slne.surf.core.core.common.transfer.redis.SurfPlayerTeleportRequestRedisEvent
import dev.slne.surf.core.paper.core.plugin
import dev.slne.surf.redis.event.OnRedisEvent

object TeleportRedisListener {
    @OnRedisEvent
    fun onTeleportRequest(event: SurfPlayerTeleportRequestRedisEvent) {
        val bukkitPlayer = event.player.bukkitPlayer ?: return
        val targetBukkitPlayer = event.target.bukkitPlayer ?: return

        targetBukkitPlayer.scheduler.run(plugin, {
            val destination = targetBukkitPlayer.location
            val targetName = targetBukkitPlayer.name

            bukkitPlayer.scheduler.run(plugin, {
                bukkitPlayer.teleportAsync(destination).thenRun {
                    NetworkTeleportCommandHandler.sendSuccess(bukkitPlayer, targetName)
                }
            }, null)
        }, null)
    }
}
