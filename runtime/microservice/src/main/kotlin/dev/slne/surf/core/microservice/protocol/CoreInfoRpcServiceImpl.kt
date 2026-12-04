package dev.slne.surf.core.microservice.protocol

import dev.slne.surf.core.core.common.protocol.CoreInfoRpcService
import dev.slne.surf.core.core.common.protocol.CoreProtocol

object CoreInfoRpcServiceImpl : CoreInfoRpcService {
    override suspend fun protocolVersion(): Int = CoreProtocol.VERSION
}
