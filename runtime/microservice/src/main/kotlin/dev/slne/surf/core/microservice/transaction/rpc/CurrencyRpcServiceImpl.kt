package dev.slne.surf.core.microservice.transaction.rpc

import dev.slne.surf.core.core.common.transaction.currency.CurrencyCreateResult
import dev.slne.surf.core.core.common.transaction.currency.CurrencyDefaultResult
import dev.slne.surf.core.core.common.transaction.currency.CurrencyEnabledResult
import dev.slne.surf.core.core.common.transaction.currency.CurrencyImpl
import dev.slne.surf.core.core.common.transaction.currency.CurrencyTransferableResult
import dev.slne.surf.core.core.common.transaction.rpc.CurrencyRpcService
import dev.slne.surf.core.microservice.transaction.db.currency.CurrencyRepository

object CurrencyRpcServiceImpl : CurrencyRpcService {
    override suspend fun findAllAndCreateDefault(): List<CurrencyImpl> =
        CurrencyRepository.findAllAndCreateDefaultCurrencyIfMissing()

    override suspend fun create(currency: CurrencyImpl): CurrencyCreateResult =
        CurrencyRepository.createCurrency(currency)

    override suspend fun makeDefault(currencyName: String): CurrencyDefaultResult =
        CurrencyRepository.makeDefaultCurrency(currencyName)

    override suspend fun setEnabled(currencyName: String, enabled: Boolean): CurrencyEnabledResult =
        CurrencyRepository.setCurrencyEnabled(currencyName, enabled)

    override suspend fun setTransferable(
        currencyName: String,
        transferable: Boolean
    ): CurrencyTransferableResult = CurrencyRepository.setCurrencyTransferable(currencyName, transferable)
}
