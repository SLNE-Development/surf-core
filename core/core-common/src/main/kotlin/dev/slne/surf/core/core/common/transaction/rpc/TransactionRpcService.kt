package dev.slne.surf.core.core.common.transaction.rpc

import dev.slne.surf.core.api.transaction.PendingTransactionResult
import dev.slne.surf.core.api.transaction.Transaction
import dev.slne.surf.core.api.transaction.TransactionCommitResult
import dev.slne.surf.core.api.transaction.TransactionResult
import dev.slne.surf.core.api.transaction.TransactionRollbackResult
import dev.slne.surf.core.core.common.transaction.ExternalDepositResult
import dev.slne.surf.core.core.common.transaction.TransactionImpl
import dev.slne.surf.rabbitmq.api.rpc.RpcService
import java.math.BigDecimal
import java.util.*
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable

/**
 * Transactions, balances and pending reservations of the transaction feature, stored by the
 * microservice. Replaces the former surf-transaction request packets
 * (`CreateTransactionRequestPacket`, `TransferTransactionCreateRequestPacket`,
 * `GetTransactionBalanceRequestPacket`, `ExternalDepositRequestPacket`) and keeps its former
 * pending-transaction RPC methods.
 */
@RpcService
interface TransactionRpcService {
    /** Persists the committed [transaction] (a deposit or withdrawal). */
    suspend fun createTransaction(transaction: TransactionImpl): TransactionResult

    /** Persists both sides of a committed transfer atomically. */
    suspend fun createTransfer(
        senderTransaction: TransactionImpl,
        receiverTransaction: TransactionImpl
    ): TransactionResult

    /** The balance of [request]'s account; see [BalanceResponse.currencyDisabled]. */
    suspend fun balance(request: BalanceRequest): BalanceResponse

    /** Credits an external deposit at most once per reference, see `ExternalDeposits`. */
    suspend fun externalDeposit(request: ExternalDepositRequest): ExternalDepositResult

    suspend fun beginTransaction(
        transaction: TransactionImpl,
        timeoutMillis: Long
    ): PendingTransactionResult

    suspend fun beginTransfer(
        senderTransaction: TransactionImpl,
        receiverTransaction: TransactionImpl,
        timeoutMillis: Long
    ): PendingTransactionResult

    suspend fun commit(identifier: UUID): TransactionCommitResult
    suspend fun rollback(identifier: UUID): TransactionRollbackResult
    suspend fun find(identifier: UUID): Transaction?
}

@Serializable
data class BalanceRequest(
    val accountId: @Contextual UUID,
    val currencyName: String,
    val ignoreDisabled: Boolean = false
)

/**
 * Balance query result.
 *
 * When [currencyDisabled] is `true`, the request did not bypass the disabled currency and
 * [balance] is zero instead of the real balance.
 */
@Serializable
data class BalanceResponse(
    val balance: @Contextual BigDecimal,
    val currencyDisabled: Boolean = false
)

/**
 * Credits [amount] of [currencyName] to the account [accountId] exactly once per [reference].
 *
 * The microservice derives the transaction identifier from [reference]
 * (see [dev.slne.surf.core.core.common.transaction.ExternalDeposits]), so the unique identifier
 * constraint rejects every further deposit with the same reference.
 */
@Serializable
data class ExternalDepositRequest(
    val accountId: @Contextual UUID,
    val currencyName: String,
    val amount: @Contextual BigDecimal,
    val reference: String
)
