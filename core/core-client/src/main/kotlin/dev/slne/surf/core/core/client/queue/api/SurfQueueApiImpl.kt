package dev.slne.surf.core.core.client.queue.api

import com.google.auto.service.AutoService
import dev.slne.surf.core.api.queue.SurfQueue
import dev.slne.surf.core.api.queue.SurfQueueApi
import dev.slne.surf.core.api.queue.SurfQueueAvailableSlotsProvider
import dev.slne.surf.core.core.client.queue.queue.DefaultSurfQueueAvailableSlotsProvider
import dev.slne.surf.core.core.common.queue.queue.RedisQueueService
import net.kyori.adventure.util.Services
import dev.slne.surf.core.api.SurfRegistration

/**
 * Exposes the queues of [RedisQueueService] as the public [SurfQueueApi].
 */
@AutoService(SurfQueueApi::class)
class SurfQueueApiImpl : SurfQueueApi, Services.Fallback {
    override fun queue(serverName: String): SurfQueue = RedisQueueService.getQueueByName(serverName)

    private val slotsProviders = SlotsProviderStack(DefaultSurfQueueAvailableSlotsProvider)

    override val availableSlotsProvider: SurfQueueAvailableSlotsProvider get() = slotsProviders.current

    override fun replaceAvailableSlotsProvider(provider: SurfQueueAvailableSlotsProvider): SurfRegistration =
        slotsProviders.push(provider)
}
