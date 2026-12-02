package dev.slne.surf.core.core.common.transaction

import dev.slne.surf.api.core.util.requiredService
import dev.slne.surf.core.api.transaction.PendingTransactionResult
import dev.slne.surf.core.api.transaction.TransactionResult
import dev.slne.surf.core.api.transaction.TransactionService
import dev.slne.surf.core.api.transaction.account.Account
import dev.slne.surf.core.api.transaction.currency.Currency
import dev.slne.surf.core.api.transaction.data.TransactionData
import java.math.BigDecimal
import java.util.*
import kotlin.time.Duration

interface CoreTransactionService : TransactionService {

    suspend fun beginDeposit(
        account: Account,
        initiator: UUID,
        amount: BigDecimal,
        currency: Currency,
        timeout: Duration,
        ignoreMinimum: Boolean,
        vararg additionalData: TransactionData,
        ignoreDisabled: Boolean
    ): PendingTransactionResult

    suspend fun beginWithdrawal(
        account: Account,
        initiator: UUID,
        amount: BigDecimal,
        currency: Currency,
        timeout: Duration,
        ignoreMinimum: Boolean,
        vararg additionalData: TransactionData,
        ignoreDisabled: Boolean
    ): PendingTransactionResult

    suspend fun beginTransfer(
        initiator: UUID,
        sender: Account,
        amount: BigDecimal,
        currency: Currency,
        receiver: Account,
        timeout: Duration,
        ignoreSenderMinimum: Boolean,
        ignoreReceiverMinimum: Boolean,
        additionalSenderData: Set<TransactionData>,
        additionalReceiverData: Set<TransactionData>,
        ignoreDisabled: Boolean
    ): PendingTransactionResult

    suspend fun deposit(
        account: Account,
        initiator: UUID,
        amount: BigDecimal,
        currency: Currency,
        ignoreMinimum: Boolean,
        vararg additionalData: TransactionData,
        ignoreDisabled: Boolean
    ): TransactionResult

    suspend fun withdraw(
        account: Account,
        initiator: UUID,
        amount: BigDecimal,
        currency: Currency,
        ignoreMinimum: Boolean,
        vararg additionalData: TransactionData,
        ignoreDisabled: Boolean
    ): TransactionResult

    suspend fun transfer(
        initiator: UUID,
        sender: Account,
        amount: BigDecimal,
        currency: Currency,
        receiver: Account,
        ignoreSenderMinimum: Boolean,
        ignoreReceiverMinimum: Boolean,
        additionalSenderData: Set<TransactionData>,
        additionalReceiverData: Set<TransactionData>,
        ignoreDisabled: Boolean
    ): TransactionResult

    suspend fun balance(
        account: Account,
        currency: Currency,
        ignoreDisabled: Boolean
    ): BigDecimal

    /**
     * The client implementation, unguarded: [TransactionService.INSTANCE] is a feature-guard proxy
     * that cannot be cast to this interface. The implementations are stateless delegates, so a
     * second instance from the service loader is fine.
     */
    companion object :
        CoreTransactionService by requiredService<TransactionService>() as CoreTransactionService
}
