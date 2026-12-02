package dev.slne.surf.core.core.common.transaction.rpc

import dev.slne.surf.core.core.common.transaction.currency.CurrencyCreateResult
import dev.slne.surf.core.core.common.transaction.currency.CurrencyDefaultResult
import dev.slne.surf.core.core.common.transaction.currency.CurrencyEnabledResult
import dev.slne.surf.core.core.common.transaction.currency.CurrencyImpl
import dev.slne.surf.core.core.common.transaction.currency.CurrencyTransferableResult
import dev.slne.surf.rabbitmq.api.rpc.RpcService

/**
 * Currencies of the transaction feature, stored by the microservice. Replaces the former
 * surf-transaction currency request packets one to one.
 */
@RpcService
interface CurrencyRpcService {
    /** Every currency, after creating the default currency if none exists yet. */
    suspend fun findAllAndCreateDefault(): List<CurrencyImpl>

    suspend fun create(currency: CurrencyImpl): CurrencyCreateResult

    suspend fun makeDefault(currencyName: String): CurrencyDefaultResult

    suspend fun setEnabled(currencyName: String, enabled: Boolean): CurrencyEnabledResult

    suspend fun setTransferable(currencyName: String, transferable: Boolean): CurrencyTransferableResult
}
