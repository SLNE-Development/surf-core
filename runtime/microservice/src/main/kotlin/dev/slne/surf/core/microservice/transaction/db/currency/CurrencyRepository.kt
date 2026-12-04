package dev.slne.surf.core.microservice.transaction.db.currency

import dev.slne.surf.core.core.common.transaction.currency.CurrencyCreateResult
import dev.slne.surf.core.core.common.transaction.currency.CurrencyDefaultResult
import dev.slne.surf.core.core.common.transaction.currency.CurrencyEnabledResult
import dev.slne.surf.core.core.common.transaction.currency.CurrencyImpl
import dev.slne.surf.core.core.common.transaction.currency.CurrencyTransferableResult

interface CurrencyRepository {

    suspend fun findAllAndCreateDefaultCurrencyIfMissing(): List<CurrencyImpl>

    suspend fun createCurrency(currency: CurrencyImpl): CurrencyCreateResult
    suspend fun makeDefaultCurrency(currencyName: String): CurrencyDefaultResult
    suspend fun setCurrencyEnabled(currencyName: String, enabled: Boolean): CurrencyEnabledResult
    suspend fun setCurrencyTransferable(
        currencyName: String,
        transferable: Boolean
    ): CurrencyTransferableResult

    /**
     * Returns whether the currency [currencyName] is enabled, or `null` if it does not exist.
     */
    suspend fun isCurrencyEnabled(currencyName: String): Boolean?

    companion object : CurrencyRepository by CurrencyRepositoryImpl()
}