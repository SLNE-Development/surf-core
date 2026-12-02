package dev.slne.surf.transaction.core.common.protocol.transaction.externalDeposit

import dev.slne.surf.rabbitmq.api.packet.RabbitRequestPacket
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.util.*

/**
 * Credits [amount] of [currencyName] to the account [accountId] exactly once per [reference].
 *
 * The microservice derives the transaction identifier from [reference]
 * (see [dev.slne.surf.transaction.core.common.transaction.ExternalDeposits]), so the unique
 * identifier constraint rejects every further deposit with the same reference.
 */
@Serializable
data class ExternalDepositRequestPacket(
    val accountId: @Contextual UUID,
    val currencyName: String,
    val amount: @Contextual BigDecimal,
    val reference: String
) : RabbitRequestPacket<ExternalDepositResponsePacket>()
