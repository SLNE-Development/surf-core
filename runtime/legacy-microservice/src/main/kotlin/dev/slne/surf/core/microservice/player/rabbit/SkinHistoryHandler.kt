package dev.slne.surf.core.microservice.player.rabbit

import dev.slne.surf.core.api.player.history.texture.TextureHistoryEntry
import dev.slne.surf.core.core.common.player.rabbit.history.texture.SaveTextureHistoryRequestPacket
import dev.slne.surf.core.core.common.player.rabbit.history.texture.SaveTextureHistoryResponsePacket
import dev.slne.surf.core.core.common.player.rabbit.history.texture.TextureHistoryRequestPacket
import dev.slne.surf.core.core.common.player.rabbit.history.texture.TextureHistoryResponsePacket
import dev.slne.surf.core.microservice.player.database.repository.SurfPlayerTextureHistoryRepository
import dev.slne.surf.rabbitmq.api.handler.RabbitHandler
import java.time.OffsetDateTime
import kotlinx.coroutines.launch

object SkinHistoryHandler {
    @RabbitHandler
    fun handleTextureHistoryRequest(request: TextureHistoryRequestPacket) {
        request.launch {
            request.respond(
                TextureHistoryResponsePacket(
                    SurfPlayerTextureHistoryRepository.getTextureHistory(
                        request.uuid
                    )
                )
            )
        }
    }

    @RabbitHandler
    fun handleSaveTextureHistoryRequest(request: SaveTextureHistoryRequestPacket) {
        request.launch {
            SurfPlayerTextureHistoryRepository.addTextureToHistory(
                request.uuid,
                TextureHistoryEntry(
                    texture = request.texture,
                    signature = request.signature,
                    lastSeen = OffsetDateTime.now(),
                    hash = request.skinHash
                )
            )

            request.respond(SaveTextureHistoryResponsePacket())
        }
    }
}