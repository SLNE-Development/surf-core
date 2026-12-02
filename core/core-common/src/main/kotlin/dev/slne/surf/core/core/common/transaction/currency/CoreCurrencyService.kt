package dev.slne.surf.core.core.common.transaction.currency

import dev.slne.surf.api.core.util.requiredService
import dev.slne.surf.core.api.transaction.currency.CurrencyService

interface CoreCurrencyService : CurrencyService {

    suspend fun createCurrency(currency: CurrencyImpl): CurrencyCreateResult
    suspend fun makeDefaultCurrency(currency: CurrencyImpl): CurrencyDefaultResult
    suspend fun setCurrencyEnabled(currency: CurrencyImpl, enabled: Boolean): CurrencyEnabledResult
    suspend fun setCurrencyTransferable(
        currency: CurrencyImpl,
        transferable: Boolean
    ): CurrencyTransferableResult

    /** The client implementation, unguarded (see `CoreTransactionService`). */
    companion object : CoreCurrencyService by requiredService<CurrencyService>() as CoreCurrencyService
}
