package dev.slne.surf.transaction.microservice.handler.transaction

import dev.slne.surf.rabbitmq.api.handler.RabbitHandler
import dev.slne.surf.transaction.core.common.protocol.transaction.externalDeposit.ExternalDepositRequestPacket
import dev.slne.surf.transaction.core.common.protocol.transaction.externalDeposit.ExternalDepositResponsePacket
import dev.slne.surf.transaction.microservice.db.transaction.TransactionRepository
import kotlinx.coroutines.launch

object ExternalDepositHandler {

    @RabbitHandler
    fun handleExternalDeposit(request: ExternalDepositRequestPacket) {
        val (accountId, currencyName, amount, reference) = request
        request.launch {
            val result = TransactionRepository.persistExternalDeposit(
                accountId,
                currencyName,
                amount,
                reference
            )
            request.respond(ExternalDepositResponsePacket(result))
        }
    }
}
