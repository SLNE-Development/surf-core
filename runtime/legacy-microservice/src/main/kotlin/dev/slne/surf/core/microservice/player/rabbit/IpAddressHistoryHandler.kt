package dev.slne.surf.core.microservice.player.rabbit

import dev.slne.surf.core.api.player.history.ip.IpAddressHistoryEntry
import dev.slne.surf.core.core.common.player.rabbit.history.ip.IpAddressHistoryRequestPacket
import dev.slne.surf.core.core.common.player.rabbit.history.ip.IpAddressHistoryResponsePacket
import dev.slne.surf.core.core.common.player.rabbit.history.ip.SaveIpAddressHistoryRequestPacket
import dev.slne.surf.core.core.common.player.rabbit.history.ip.SaveIpAddressHistoryResponsePacket
import dev.slne.surf.core.microservice.player.database.repository.SurfPlayerIpAddressHistoryRepository
import dev.slne.surf.rabbitmq.api.handler.RabbitHandler
import java.time.OffsetDateTime
import kotlinx.coroutines.launch

object IpAddressHistoryHandler {
    @RabbitHandler
    fun handleIpAddressHistoryRequest(request: IpAddressHistoryRequestPacket) {
        request.launch {
            request.respond(
                IpAddressHistoryResponsePacket(
                    SurfPlayerIpAddressHistoryRepository.getIpAddressHistory(
                        request.uuid
                    )
                )
            )
        }
    }

    @RabbitHandler
    fun handleSaveIpAddressHistoryRequest(request: SaveIpAddressHistoryRequestPacket) {
        request.launch {
            SurfPlayerIpAddressHistoryRepository.addIpAddressToHistory(
                request.uuid,
                IpAddressHistoryEntry(
                    address = request.ipAddress,
                    lastSeen = OffsetDateTime.now()
                )
            )

            request.respond(SaveIpAddressHistoryResponsePacket())
        }
    }
}