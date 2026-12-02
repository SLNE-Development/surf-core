package dev.slne.surf.core.microservice.player.rpc

import dev.slne.surf.core.core.common.player.rpc.HistoryRpcService
import dev.slne.surf.core.microservice.player.repository.SurfPlayerIpAddressHistoryRepository
import dev.slne.surf.core.microservice.player.repository.SurfPlayerNameHistoryRepository
import dev.slne.surf.core.microservice.player.repository.SurfPlayerTextureHistoryRepository
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import java.util.*

object HistoryRpcServiceImpl : HistoryRpcService {
    override suspend fun findNameHistory(uuid: UUID) =
        suspendTransaction { SurfPlayerNameHistoryRepository.getNameHistory(uuid) }

    override suspend fun findIpHistory(uuid: UUID) =
        suspendTransaction { SurfPlayerIpAddressHistoryRepository.getIpAddressHistory(uuid) }

    override suspend fun findTextureHistory(uuid: UUID) =
        suspendTransaction { SurfPlayerTextureHistoryRepository.getTextureHistory(uuid) }
}
