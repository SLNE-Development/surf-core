package dev.slne.surf.core.microservice.player.rpc

import dev.slne.surf.core.core.common.player.rpc.PlayerJoin
import dev.slne.surf.core.core.common.player.rpc.PlayerRecord
import dev.slne.surf.core.core.common.player.rpc.PlayerRpcService
import dev.slne.surf.core.microservice.player.repository.SurfPlayerIpAddressHistoryRepository
import dev.slne.surf.core.microservice.player.repository.SurfPlayerNameHistoryRepository
import dev.slne.surf.core.microservice.player.repository.SurfPlayerRepository
import dev.slne.surf.core.microservice.player.repository.SurfPlayerTextureHistoryRepository
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import java.net.InetAddress
import java.time.OffsetDateTime
import java.util.*

object PlayerRpcServiceImpl : PlayerRpcService {
    override suspend fun findByUuid(uuid: UUID): PlayerRecord? =
        suspendTransaction { SurfPlayerRepository.findByUuid(uuid) }

    override suspend fun findByName(name: String): PlayerRecord? =
        suspendTransaction { SurfPlayerRepository.findByName(name) }

    override suspend fun findKnownNames(): List<String> =
        suspendTransaction { SurfPlayerRepository.knownNames() }

    override suspend fun recordJoin(join: PlayerJoin): PlayerRecord = suspendTransaction {
        val now = OffsetDateTime.now()
        SurfPlayerRepository.recordJoin(join.uuid, join.name, join.server, join.proxy, now)
        SurfPlayerNameHistoryRepository.addIfChanged(join.uuid, join.name, now)

        val address = join.ipAddress?.let { runCatching { InetAddress.getByName(it) }.getOrNull() }
        if (address != null) {
            SurfPlayerIpAddressHistoryRepository.addIfChanged(join.uuid, address, now)
        }

        val texture = join.textureValue
        val signature = join.textureSignature
        if (texture != null && signature != null) {
            SurfPlayerTextureHistoryRepository.addIfChanged(join.uuid, texture, signature, now)
        }

        SurfPlayerRepository.findByUuid(join.uuid) ?: error("Player ${join.uuid} was not stored")
    }

    override suspend fun recordLeave(uuid: UUID, server: String?, proxy: String?) = suspendTransaction {
        SurfPlayerRepository.recordLeave(uuid, server, proxy, OffsetDateTime.now())
    }
}
