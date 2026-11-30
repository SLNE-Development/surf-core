package dev.slne.surf.core.core.client.player.history

import com.google.auto.service.AutoService
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.player.history.ip.IpAddressHistory
import dev.slne.surf.core.core.client.ClientCoreInstance
import dev.slne.surf.core.core.common.player.history.SurfPlayerIpAddressHistoryService
import dev.slne.surf.core.core.common.player.rabbit.history.ip.IpAddressHistoryRequestPacket
import dev.slne.surf.core.core.common.player.rabbit.history.ip.SaveIpAddressHistoryRequestPacket
import java.util.*

@AutoService(SurfPlayerIpAddressHistoryService::class)
class SurfPlayerIpAddressHistoryServiceImpl : SurfPlayerIpAddressHistoryService {
    override suspend fun handleNewIpAddress(surfPlayer: SurfPlayer) {
        val currentIpAddress = surfPlayer.lastKnownIpAddress ?: return
        val latestLogged = getIpAddressHistory(surfPlayer.uuid).getLatestIpAddress()

        if (latestLogged == null || latestLogged != currentIpAddress) {
            ClientCoreInstance.rabbitApi.sendRequest(
                SaveIpAddressHistoryRequestPacket(
                    surfPlayer.uuid,
                    currentIpAddress
                )
            )
        }
    }

    override suspend fun getIpAddressHistory(uuid: UUID): IpAddressHistory {
        return ClientCoreInstance.rabbitApi.sendRequest(IpAddressHistoryRequestPacket(uuid)).history
    }
}