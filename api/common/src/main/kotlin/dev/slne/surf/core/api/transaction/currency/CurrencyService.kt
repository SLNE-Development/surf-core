package dev.slne.surf.core.api.transaction.currency

import dev.slne.surf.core.api.feature.requiredFeatureService
import dev.slne.surf.core.api.transaction.util.InternalTransactionApi

/**
 * Internal service for managing and resolving currencies.
 *
 * [CurrencyService] provides access to all registered currencies and the
 * system-wide default currency. It is used internally by the transaction
 * feature to resolve and validate currency instances.
 *
 * This API is strictly internal to the transaction feature and must not
 * be used by external consumers.
 */
@InternalTransactionApi
interface CurrencyService {
    /**
     * The default currency of the system.
     */
    val defaultCurrency: Currency

    /**
     * All currencies registered in the system.
     */
    val currencies: Set<Currency>

    /**
     * Returns a currency by its technical [name], or `null` if none exists.
     *
     * @param name the technical name of the currency
     * @return the resolved currency or `null`
     */
    fun getCurrencyByName(name: String): Currency?

    companion object : CurrencyService by instance {
        val INSTANCE get() = instance
    }
}

@OptIn(InternalTransactionApi::class)
private val instance = requiredFeatureService<CurrencyService>("transaction")
