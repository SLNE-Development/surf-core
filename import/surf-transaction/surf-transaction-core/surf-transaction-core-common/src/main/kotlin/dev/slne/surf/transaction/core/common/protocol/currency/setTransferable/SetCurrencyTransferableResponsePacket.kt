package dev.slne.surf.transaction.core.common.protocol.currency.setTransferable

import dev.slne.surf.rabbitmq.api.packet.RabbitResponsePacket
import dev.slne.surf.transaction.core.common.currency.CurrencyTransferableResult
import kotlinx.serialization.Serializable

@Serializable
data class SetCurrencyTransferableResponsePacket(val result: CurrencyTransferableResult) :
    RabbitResponsePacket()
