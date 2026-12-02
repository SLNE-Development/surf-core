package dev.slne.surf.transaction.core.common.protocol.currency.setTransferable

import dev.slne.surf.rabbitmq.api.packet.RabbitRequestPacket
import kotlinx.serialization.Serializable

@Serializable
data class SetCurrencyTransferableRequestPacket(
    val currencyName: String,
    val transferable: Boolean
) : RabbitRequestPacket<SetCurrencyTransferableResponsePacket>()
