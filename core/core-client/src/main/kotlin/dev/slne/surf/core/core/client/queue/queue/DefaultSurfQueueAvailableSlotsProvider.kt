package dev.slne.surf.core.core.client.queue.queue

import dev.slne.surf.core.api.queue.SurfQueueAvailableSlotsProvider
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.client.queue.platform.QueuePlatform
import dev.slne.surf.core.api.SurfCoreApi

object DefaultSurfQueueAvailableSlotsProvider : SurfQueueAvailableSlotsProvider {
    override suspend fun getAvailableSlots(server: SurfServer): Int {
        return if (SurfCoreApi.currentServer().name == server.name) {
            QueuePlatform.maxPlayers() - QueuePlatform.onlinePlayerCount()
        } else {
            server.freeSlots
        }
    }
}
