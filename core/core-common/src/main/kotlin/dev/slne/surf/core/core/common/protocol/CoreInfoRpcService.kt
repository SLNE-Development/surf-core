package dev.slne.surf.core.core.common.protocol

import dev.slne.surf.rabbitmq.api.rpc.RpcService

/** Information about the microservice itself. Must never change incompatibly. */
@RpcService
interface CoreInfoRpcService {
    /** The [CoreProtocol.VERSION] the microservice was built with. */
    suspend fun protocolVersion(): Int
}
