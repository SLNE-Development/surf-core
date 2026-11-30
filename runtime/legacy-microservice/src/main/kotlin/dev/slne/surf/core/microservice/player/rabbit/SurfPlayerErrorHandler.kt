package dev.slne.surf.core.microservice.player.rabbit

import dev.slne.surf.core.core.common.player.rabbit.error.SaveSurfPlayerErrorRequestPacket
import dev.slne.surf.core.core.common.player.rabbit.error.SingleSurfPlayerErrorResponsePacket
import dev.slne.surf.core.microservice.player.database.repository.SurfPlayerErrorRepository
import dev.slne.surf.rabbitmq.api.handler.RabbitHandler
import kotlinx.coroutines.launch

object SurfPlayerErrorHandler {
    @RabbitHandler
    fun handleSavePlayerError(packet: SaveSurfPlayerErrorRequestPacket) = packet.launch {
        packet.respond(
            SingleSurfPlayerErrorResponsePacket(
                SurfPlayerErrorRepository.saveError(
                    playerUuid = packet.playerUuid,
                    occurredOn = packet.occurredOn,
                    occurredAt = packet.occurredAt,
                    staffMessage = packet.staffMessage,
                    errorCode = packet.errorCode
                )
            )
        )
    }
}