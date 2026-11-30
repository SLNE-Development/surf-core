package dev.slne.surf.core.core.common.player.rpc

import dev.slne.surf.core.api.player.history.ip.IpAddressHistory
import dev.slne.surf.core.api.player.history.name.NameHistory
import dev.slne.surf.core.api.player.history.texture.TextureHistory
import dev.slne.surf.rabbitmq.api.rpc.RpcService
import java.util.*

/**
 * The name, IP address and skin histories of players, owned by the microservice (feature
 * `history`). Entries are added by [PlayerRpcService.recordJoin].
 */
@RpcService
interface HistoryRpcService {
    suspend fun findNameHistory(uuid: UUID): NameHistory
    suspend fun findIpHistory(uuid: UUID): IpAddressHistory
    suspend fun findTextureHistory(uuid: UUID): TextureHistory
}
