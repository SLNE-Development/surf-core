package dev.slne.surf.core.core.common.transaction

import dev.slne.surf.core.api.transaction.Transaction
import dev.slne.surf.core.api.transaction.SurfTransactionApi
import dev.slne.surf.core.api.transaction.TransactionState
import dev.slne.surf.core.api.transaction.currency.Currency
import dev.slne.surf.core.api.transaction.data.TransactionData
import java.math.BigDecimal
import java.time.Instant
import java.util.*
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable
import org.jetbrains.annotations.Unmodifiable

/**
 * Serializable [Transaction] snapshot exchanged between clients and the microservice.
 *
 * [ignoreDisabledCurrency] is a request-time flag that lets the write proceed for a disabled
 * currency. It is not persisted, so stored snapshots always report `false`.
 */
@Serializable
data class TransactionImpl(
    override val identifier: @Contextual UUID,
    override val initiator: @Contextual UUID?,
    override val senderAccountId: @Contextual UUID?,
    override val receiverAccountId: @Contextual UUID?,
    val currencyName: String,
    override val amount: @Contextual BigDecimal,
    override val data: @Unmodifiable Set<TransactionData>,
    override val ignoreMinimumAmount: Boolean = false,
    override val state: TransactionState = TransactionState.COMMITTED,
    override val expiresAt: @Contextual Instant? = null,
    val ignoreDisabledCurrency: Boolean = false
) : Transaction {
    override val currency: Currency
        get() = SurfTransactionApi.findCurrency(currencyName)
            ?: error("Currency with name '$currencyName' not found. Ensure the currency is registered in the system.")

    override suspend fun senderAccount() = senderAccountId?.let { SurfTransactionApi.findAccount(it) }
    override suspend fun receiverAccount() = receiverAccountId?.let { SurfTransactionApi.findAccount(it) }

    override suspend fun commit() = SurfTransactionApi.commitTransaction(identifier)
    override suspend fun rollback() = SurfTransactionApi.rollbackTransaction(identifier)
    override suspend fun refresh() = SurfTransactionApi.findTransaction(identifier)
}
