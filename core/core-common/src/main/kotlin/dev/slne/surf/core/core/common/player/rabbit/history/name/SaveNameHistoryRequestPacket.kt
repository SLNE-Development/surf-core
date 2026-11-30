package dev.slne.surf.core.core.common.player.rabbit.history.name

import dev.slne.surf.api.core.serializer.java.uuid.SerializableUUID
import dev.slne.surf.rabbitmq.api.packet.RabbitRequestPacket
import kotlinx.serialization.Serializable

@Serializable
data class SaveNameHistoryRequestPacket(
    val uuid: SerializableUUID,
    val name: String
) : RabbitRequestPacket<SaveNameHistoryResponsePacket>()
