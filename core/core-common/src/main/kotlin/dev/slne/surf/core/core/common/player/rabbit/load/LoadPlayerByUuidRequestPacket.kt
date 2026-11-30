package dev.slne.surf.core.core.common.player.rabbit.load

import dev.slne.surf.api.core.serializer.java.uuid.SerializableUUID
import dev.slne.surf.core.core.common.player.rabbit.OptionalSurfPlayerResponsePacket
import dev.slne.surf.rabbitmq.api.packet.RabbitRequestPacket
import kotlinx.serialization.Serializable

@Serializable
data class LoadPlayerByUuidRequestPacket(
    val uuid: SerializableUUID
) : RabbitRequestPacket<OptionalSurfPlayerResponsePacket>()