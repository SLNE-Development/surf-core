package dev.slne.surf.transaction.core.common.protocol.transaction.externalDeposit

import dev.slne.surf.rabbitmq.api.packet.RabbitResponsePacket
import dev.slne.surf.transaction.core.common.transaction.ExternalDepositResult
import kotlinx.serialization.Serializable

@Serializable
data class ExternalDepositResponsePacket(val result: ExternalDepositResult) :
    RabbitResponsePacket()
