package dev.slne.surf.core.core.client.queue.queue

import dev.slne.surf.core.api.queue.SurfQueueAvailableSlotsProvider
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.client.queue.platform.QueuePlatform

object DefaultSurfQueueAvailableSlotsProvider : SurfQueueAvailableSlotsProvider {
    override suspend fun getAvailableSlots(server: SurfServer): Int {
        return if (SurfServer.current().name == server.name) {
            QueuePlatform.maxPlayers() - QueuePlatform.onlinePlayerCount()
        } else {
            server.maxPlayers - server.getPlayers().size
        }
    }
}
