package dev.slne.surf.core.core.common

import dev.slne.surf.core.core.common.clan.ClanCoreSerializerModule
import dev.slne.surf.core.core.common.transaction.CoreTransactionSerializerModule
import kotlinx.serialization.modules.SerializersModule

/**
 * Name of the single RabbitMQ connection (queue) and Redis connection every surf-core process
 * opens: all features of every platform and the microservice share them. The microservice and
 * all clients must use the same name, because the server consumes requests from the queue with
 * this name.
 */
const val CORE_CONNECTION_NAME = "surf-core"

/**
 * Serializers required on the shared `surf-core` RabbitMQ connection. Both the microservice and
 * the clients must use this module so polymorphic payloads of every feature can be (de)serialized.
 */
object CoreSerializerModule {
    val module = SerializersModule {
        include(ClanCoreSerializerModule.module)
        include(CoreTransactionSerializerModule.module)
    }
}
