package dev.slne.surf.core.core.common.player.rabbit.history.ip

import dev.slne.surf.rabbitmq.api.packet.RabbitResponsePacket
import kotlinx.serialization.Serializable

@Serializable
class SaveIpAddressHistoryResponsePacket : RabbitResponsePacket()