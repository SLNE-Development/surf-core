package dev.slne.surf.core.microservice.transaction.rpc

import dev.slne.surf.core.core.common.transaction.ExternalDepositResult
import dev.slne.surf.core.core.common.transaction.TransactionImpl
import dev.slne.surf.core.core.common.transaction.rpc.BalanceRequest
import dev.slne.surf.core.core.common.transaction.rpc.BalanceResponse
import dev.slne.surf.core.core.common.transaction.rpc.ExternalDepositRequest
import dev.slne.surf.core.core.common.transaction.rpc.TransactionRpcService
import dev.slne.surf.core.microservice.transaction.db.currency.CurrencyRepository
import dev.slne.surf.core.microservice.transaction.db.transaction.TransactionRepository
import java.math.BigDecimal
import java.util.*

object TransactionRpcServiceImpl : TransactionRpcService {
    override suspend fun createTransaction(transaction: TransactionImpl) =
        TransactionRepository.persistTransaction(transaction)

    override suspend fun createTransfer(
        senderTransaction: TransactionImpl,
        receiverTransaction: TransactionImpl
    ) = TransactionRepository.transfer(senderTransaction, receiverTransaction)

    override suspend fun balance(request: BalanceRequest): BalanceResponse {
        val (accountId, currencyName, ignoreDisabled) = request

        // A disabled currency reports a zero balance unless the caller bypasses it; an unknown
        // currency (null) falls through to the balance query, as before.
        if (!ignoreDisabled && CurrencyRepository.isCurrencyEnabled(currencyName) == false) {
            return BalanceResponse(BigDecimal.ZERO, currencyDisabled = true)
        }

        return BalanceResponse(TransactionRepository.balanceDecimal(accountId, currencyName))
    }

    override suspend fun externalDeposit(request: ExternalDepositRequest): ExternalDepositResult {
        val (accountId, currencyName, amount, reference) = request
        return TransactionRepository.persistExternalDeposit(
            accountId,
            currencyName,
            amount,
            reference
        )
    }

    override suspend fun beginTransaction(
        transaction: TransactionImpl,
        timeoutMillis: Long
    ) = TransactionRepository.persistPendingTransaction(transaction, timeoutMillis)

    override suspend fun beginTransfer(
        senderTransaction: TransactionImpl,
        receiverTransaction: TransactionImpl,
        timeoutMillis: Long
    ) = TransactionRepository.pendingTransfer(
        senderTransaction,
        receiverTransaction,
        timeoutMillis
    )

    override suspend fun commit(identifier: UUID) = TransactionRepository.commit(identifier)
    override suspend fun rollback(identifier: UUID) = TransactionRepository.rollback(identifier)
    override suspend fun find(identifier: UUID) = TransactionRepository.find(identifier)
}
