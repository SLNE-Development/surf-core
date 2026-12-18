package dev.slne.surf.core.minestom.queue.platform

import com.google.auto.service.AutoService
import dev.slne.surf.api.minestom.coroutine.minestomAsyncScope
import dev.slne.surf.api.minestom.extension.ConnectionManager
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.client.queue.platform.QueuePlatform
import dev.slne.surf.core.core.client.queue.platform.TransferKickReason
import java.util.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import dev.slne.surf.core.api.SurfCoreApi

@AutoService(QueuePlatform::class)
class MinestomQueuePlatform : QueuePlatform {
    override fun maxPlayers() = SurfCoreApi.currentServer().maxPlayers

    override fun onlinePlayerCount() = ConnectionManager.onlinePlayerCount

    /**
     * Minestom exposes no rejection reason, so every refused connection is reported as
     * [TransferKickReason.OTHER].
     */
    override fun consumeKickReason(uuid: UUID) = TransferKickReason.OTHER

    override fun launchAsync(block: suspend CoroutineScope.() -> Unit) =
        minestomAsyncScope.launch(block = block)
}
