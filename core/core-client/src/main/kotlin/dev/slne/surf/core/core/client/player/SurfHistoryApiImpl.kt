package dev.slne.surf.core.core.client.player

import com.google.auto.service.AutoService
import dev.slne.surf.core.api.player.SurfHistoryApi
import dev.slne.surf.core.core.client.player.rpc.historyRpcService
import dev.slne.surf.core.core.client.player.rpc.playerRpcService
import dev.slne.surf.core.core.client.util.resolvePlayerName
import dev.slne.surf.core.core.common.player.PlayerSessionService
import java.time.OffsetDateTime
import java.util.*

@AutoService(SurfHistoryApi::class)
class SurfHistoryApiImpl : SurfHistoryApi {
    override suspend fun firstSeen(uuid: UUID): OffsetDateTime? =
        PlayerSessionService.find(uuid)?.firstSeen ?: playerRpcService.findByUuid(uuid)?.firstSeen

    override suspend fun lastSeen(uuid: UUID): OffsetDateTime? =
        if (PlayerSessionService.find(uuid) != null) OffsetDateTime.now()
        else playerRpcService.findByUuid(uuid)?.lastSeen

    override suspend fun lastKnownName(uuid: UUID): String? = resolvePlayerName(uuid)

    override suspend fun nameHistory(uuid: UUID) = historyRpcService.findNameHistory(uuid)
    override suspend fun ipHistory(uuid: UUID) = historyRpcService.findIpHistory(uuid)
    override suspend fun textureHistory(uuid: UUID) = historyRpcService.findTextureHistory(uuid)
}
