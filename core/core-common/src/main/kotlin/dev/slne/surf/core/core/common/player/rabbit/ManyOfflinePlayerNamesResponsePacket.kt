package dev.slne.surf.core.core.common.player.rabbit

import dev.slne.surf.core.api.player.cache.OfflinePlayerNameCache
import dev.slne.surf.rabbitmq.api.packet.RabbitResponsePacket
import kotlinx.serialization.Serializable

@Serializable
data class ManyOfflinePlayerNamesResponsePacket(
    val entries: List<OfflinePlayerNameCache.Entry>
) : RabbitResponsePacket()
