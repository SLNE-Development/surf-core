package dev.slne.surf.core.core.common.player.rabbit.load

import dev.slne.surf.core.core.common.player.rabbit.ManyOfflinePlayerNamesResponsePacket
import dev.slne.surf.rabbitmq.api.packet.RabbitRequestPacket
import kotlinx.serialization.Serializable

@Serializable
class LoadOfflinePlayerNameEntriesRequestPacket :
    RabbitRequestPacket<ManyOfflinePlayerNamesResponsePacket>()
