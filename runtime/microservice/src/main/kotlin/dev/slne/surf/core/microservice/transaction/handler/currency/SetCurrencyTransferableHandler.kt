package dev.slne.surf.transaction.microservice.handler.currency

import dev.slne.surf.rabbitmq.api.handler.RabbitHandler
import dev.slne.surf.transaction.core.common.protocol.currency.setTransferable.SetCurrencyTransferableRequestPacket
import dev.slne.surf.transaction.core.common.protocol.currency.setTransferable.SetCurrencyTransferableResponsePacket
import dev.slne.surf.transaction.microservice.db.currency.CurrencyRepository
import kotlinx.coroutines.launch

object SetCurrencyTransferableHandler {

    @RabbitHandler
    fun handleSetCurrencyTransferable(request: SetCurrencyTransferableRequestPacket) {
        request.launch {
            val result = CurrencyRepository.setCurrencyTransferable(
                request.currencyName,
                request.transferable
            )
            request.respond(SetCurrencyTransferableResponsePacket(result))
        }
    }
}
