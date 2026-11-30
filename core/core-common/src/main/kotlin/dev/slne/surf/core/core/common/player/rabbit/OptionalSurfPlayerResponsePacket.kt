package dev.slne.surf.core.core.common.player.rabbit

import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.rabbitmq.api.packet.RabbitResponsePacket
import kotlinx.serialization.Serializable

@Serializable
data class OptionalSurfPlayerResponsePacket(
    val player: SurfPlayer?
) : RabbitResponsePacket()
