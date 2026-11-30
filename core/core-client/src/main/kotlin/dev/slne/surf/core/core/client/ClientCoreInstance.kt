package dev.slne.surf.core.core.client

import dev.slne.surf.core.core.common.CoreInstance
import dev.slne.surf.rabbitmq.api.ClientRabbitMQApi
import dev.slne.surf.redis.RedisApi

/**
 * The [CoreInstance] of every client platform: the connections of [SurfCoreClient].
 *
 * No companion delegating to [CoreInstance.INSTANCE]: the platform implementation is created
 * while [CoreInstance] initializes, and initializing this interface (it has default methods) must
 * not read [CoreInstance.INSTANCE] back. Use [SurfCoreClient] directly.
 */
interface ClientCoreInstance : CoreInstance {
    override val rabbitApi: ClientRabbitMQApi get() = SurfCoreClient.rabbitApi
    override val redisApi: RedisApi get() = SurfCoreClient.redisApi
}
