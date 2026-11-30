package dev.slne.surf.core.microservice.player.rabbit

import dev.slne.surf.core.core.common.player.rabbit.ManyOfflinePlayerNamesResponsePacket
import dev.slne.surf.core.core.common.player.rabbit.OptionalSurfPlayerResponsePacket
import dev.slne.surf.core.core.common.player.rabbit.load.LoadOfflinePlayerNameEntriesRequestPacket
import dev.slne.surf.core.core.common.player.rabbit.load.LoadPlayerByNameRequestPacket
import dev.slne.surf.core.core.common.player.rabbit.load.LoadPlayerByUuidRequestPacket
import dev.slne.surf.core.core.common.player.rabbit.save.SaveSurfPlayerRequestPacket
import dev.slne.surf.core.core.common.player.rabbit.save.SaveSurfPlayerResponsePacket
import dev.slne.surf.core.microservice.player.database.repository.SurfPlayerRepository
import dev.slne.surf.rabbitmq.api.handler.RabbitHandler
import kotlinx.coroutines.launch

object SurfPlayerHandler {
    @RabbitHandler
    fun handleSavePlayerRequest(request: SaveSurfPlayerRequestPacket) {
        request.launch {
            SurfPlayerRepository.savePlayer(
                uuid = request.uuid,
                name = request.name,
                firstSeen = request.firstSeen,
                lastSeen = request.lastSeen,
                latestServer = request.latestServer,
                latestProxy = request.latestProxy
            )

            request.respond(SaveSurfPlayerResponsePacket())
        }
    }

    @RabbitHandler
    fun handleLoadByUuidRequest(request: LoadPlayerByUuidRequestPacket) {
        request.launch {
            request.respond(
                OptionalSurfPlayerResponsePacket(
                    SurfPlayerRepository.loadPlayerByUuid(
                        request.uuid
                    )
                )
            )
        }
    }

    @RabbitHandler
    fun handleLoadByNameRequest(request: LoadPlayerByNameRequestPacket) {
        request.launch {
            request.respond(
                OptionalSurfPlayerResponsePacket(
                    SurfPlayerRepository.loadPlayerByName(
                        request.name
                    )
                )
            )
        }
    }

    @RabbitHandler
    fun handleLoadOfflinePlayerNameEntriesRequest(request: LoadOfflinePlayerNameEntriesRequestPacket) =
        request.launch {
            request.respond(
                ManyOfflinePlayerNamesResponsePacket(
                    SurfPlayerRepository.loadOfflinePlayerNameEntries()
                )
            )
        }
}