package dev.slne.surf.core.core.common.player.rabbit.load

import dev.slne.surf.core.core.common.player.rabbit.OptionalSurfPlayerResponsePacket
import dev.slne.surf.rabbitmq.api.packet.RabbitRequestPacket
import kotlinx.serialization.Serializable

@Serializable
data class LoadPlayerByNameRequestPacket(
    val name: String
) : RabbitRequestPacket<OptionalSurfPlayerResponsePacket>()