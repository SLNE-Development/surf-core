package dev.slne.surf.core.microservice.player.rabbit

import dev.slne.surf.core.api.player.history.name.NameHistoryEntry
import dev.slne.surf.core.core.common.player.rabbit.history.name.NameHistoryRequestPacket
import dev.slne.surf.core.core.common.player.rabbit.history.name.NameHistoryResponsePacket
import dev.slne.surf.core.core.common.player.rabbit.history.name.SaveNameHistoryRequestPacket
import dev.slne.surf.core.core.common.player.rabbit.history.name.SaveNameHistoryResponsePacket
import dev.slne.surf.core.microservice.player.database.repository.SurfPlayerNameHistoryRepository
import dev.slne.surf.rabbitmq.api.handler.RabbitHandler
import java.time.OffsetDateTime
import kotlinx.coroutines.launch

object NameHistoryHandler {
    @RabbitHandler
    fun handleNameHistoryRequest(request: NameHistoryRequestPacket) {
        request.launch {
            request.respond(
                NameHistoryResponsePacket(
                    SurfPlayerNameHistoryRepository.getNameHistory(
                        request.uuid
                    )
                )
            )
        }
    }

    @RabbitHandler
    fun handleSaveNameHistoryRequest(request: SaveNameHistoryRequestPacket) {
        request.launch {
            SurfPlayerNameHistoryRepository.addNameToHistory(
                request.uuid, NameHistoryEntry(
                    request.name,
                    OffsetDateTime.now()
                )
            )

            request.respond(SaveNameHistoryResponsePacket())
        }
    }
}