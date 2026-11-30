package dev.slne.surf.core.core.client

import dev.slne.surf.core.core.common.CoreInstance
import dev.slne.surf.rabbitmq.api.ClientRabbitMQApi
import dev.slne.surf.redis.RedisApi

/** The [CoreInstance] of every client platform: the connections of [SurfCoreClient]. */
interface ClientCoreInstance : CoreInstance {
    override val rabbitApi: ClientRabbitMQApi get() = SurfCoreClient.rabbitApi
    override val redisApi: RedisApi get() = SurfCoreClient.redisApi

    companion object : ClientCoreInstance by CoreInstance.INSTANCE as ClientCoreInstance {
        val INSTANCE get() = CoreInstance.INSTANCE as ClientCoreInstance
    }
}
