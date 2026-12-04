package dev.slne.surf.core.microservice.transaction.db.transaction

import dev.slne.surf.api.core.util.SerializableError
import dev.slne.surf.core.api.transaction.*
import dev.slne.surf.core.core.common.transaction.ExternalDepositResult
import dev.slne.surf.core.core.common.transaction.ExternalDeposits
import dev.slne.surf.core.core.common.transaction.TransactionImpl
import dev.slne.surf.core.microservice.transaction.db.transaction.access.TransactionLifecycle
import dev.slne.surf.core.microservice.transaction.db.transaction.access.TransactionReader
import dev.slne.surf.core.microservice.transaction.db.transaction.access.TransactionWriteResult
import dev.slne.surf.core.microservice.transaction.db.transaction.access.TransactionWriter
import dev.slne.surf.core.microservice.transaction.db.transaction.support.TransactionErrors
import dev.slne.surf.core.microservice.transaction.db.transaction.support.TransactionRules
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import java.math.BigDecimal
import java.util.*
import kotlin.coroutines.cancellation.CancellationException

/**
 * Orchestrates the persistence components and maps their outcomes to the API result types.
 *
 * Error contract: committed operations report unexpected failures as
 * [TransactionResult.DatabaseError], while pending operations and lifecycle transitions let them
 * propagate to the RPC layer.
 */
internal class TransactionRepositoryImpl : TransactionRepository {
    private val reader = TransactionReader()
    private val writer = TransactionWriter(reader)
    private val lifecycle = TransactionLifecycle(reader)

    override suspend fun persistTransaction(
        transaction: TransactionImpl
    ): TransactionResult = reportUnexpectedAs("persistTransaction", TransactionResult::DatabaseError) {
        writer.writeCommitted(listOf(transaction)).asTransactionResult(
            onInsufficientFunds = TransactionResult.ReceiverInsufficientFunds,
            onWritten = { TransactionResult.Success(it.single()) }
        )
    }

    override suspend fun persistExternalDeposit(
        accountId: UUID,
        currencyName: String,
        amount: BigDecimal,
        reference: String
    ): ExternalDepositResult {
        val normalizedReference = ExternalDeposits.normalizeReference(reference)
        if (normalizedReference != reference || amount.signum() <= 0) {
            return ExternalDepositResult.InvalidRequest(TransactionErrors.invalidExternalDeposit())
        }

        val transaction = ExternalDeposits.transaction(accountId, currencyName, amount, reference)
        return reportUnexpectedAs("persistExternalDeposit", ExternalDepositResult::DatabaseError) {
            writer.writeCommitted(listOf(transaction)).asExternalDepositResult(reference)
        }
    }

    override suspend fun persistPendingTransaction(
        transaction: TransactionImpl,
        timeoutMillis: Long
    ): PendingTransactionResult {
        if (timeoutMillis <= 0) return PendingTransactionResult.InvalidTimeout

        return writer.writePending(listOf(transaction), timeoutMillis).asPendingResult(
            onInsufficientFunds = PendingTransactionResult.ReceiverInsufficientFunds,
            onWritten = { PendingTransactionResult.Created(it.single()) }
        )
    }

    override suspend fun transfer(
        senderTransaction: TransactionImpl,
        receiverTransaction: TransactionImpl
    ): TransactionResult {
        if (!TransactionRules.isMirroredTransferPair(senderTransaction, receiverTransaction)) {
            return TransactionResult.DatabaseError(TransactionErrors.invalidTransferPair())
        }

        return reportUnexpectedAs("transfer", TransactionResult::DatabaseError) {
            writer.writeCommitted(listOf(senderTransaction, receiverTransaction))
                .asTransactionResult(
                    onInsufficientFunds = TransactionResult.SenderInsufficientFunds,
                    onWritten = { (sender, receiver) ->
                        TransactionResult.TransferSuccess(sender, receiver)
                    }
                )
        }
    }

    override suspend fun pendingTransfer(
        senderTransaction: TransactionImpl,
        receiverTransaction: TransactionImpl,
        timeoutMillis: Long
    ): PendingTransactionResult {
        if (timeoutMillis <= 0) return PendingTransactionResult.InvalidTimeout
        if (!TransactionRules.isMirroredTransferPair(senderTransaction, receiverTransaction)) {
            return PendingTransactionResult.InvalidRequest(TransactionErrors.invalidTransferPair())
        }

        return writer.writePending(listOf(senderTransaction, receiverTransaction), timeoutMillis)
            .asPendingResult(
                onInsufficientFunds = PendingTransactionResult.SenderInsufficientFunds,
                onWritten = { (sender, receiver) ->
                    PendingTransactionResult.TransferCreated(sender, receiver)
                }
            )
    }

    override suspend fun commit(identifier: UUID): TransactionCommitResult {
        val transition = lifecycle.transition(identifier, TransactionState.COMMITTED)
            ?: return TransactionCommitResult.NotFound

        return if (transition.applied) {
            TransactionCommitResult.Committed(transition.snapshot)
        } else {
            TransactionRules.commitOutcome(transition.snapshot)
        }
    }

    override suspend fun rollback(identifier: UUID): TransactionRollbackResult {
        val transition = lifecycle.transition(identifier, TransactionState.ROLLED_BACK)
            ?: return TransactionRollbackResult.NotFound

        return if (transition.applied) {
            TransactionRollbackResult.RolledBack(transition.snapshot)
        } else {
            TransactionRules.rollbackOutcome(transition.snapshot)
        }
    }

    override suspend fun find(
        identifier: UUID
    ): Transaction? = suspendTransaction(readOnly = true) {
        reader.find(identifier)?.currentSnapshot()
    }

    override suspend fun expireTransactions(): Int = lifecycle.expireAllDue()

    override suspend fun balanceDecimal(
        accountId: UUID,
        currencyName: String
    ): BigDecimal = suspendTransaction(readOnly = true) {
        reader.availableBalance(accountId, currencyName)
    }

    /**
     * Runs [block]; an unexpected failure of [operation] is reported and logged here and returned
     * to the caller as [onError] of its error code.
     */
    private suspend fun <T> reportUnexpectedAs(
        operation: String,
        onError: (SerializableError) -> T,
        block: suspend () -> T
    ): T = try {
        block()
    } catch (cause: CancellationException) {
        throw cause
    } catch (cause: Exception) {
        onError(TransactionErrors.unexpected(cause, operation))
    }
}

private inline fun TransactionWriteResult.asTransactionResult(
    onInsufficientFunds: TransactionResult,
    onWritten: (List<TransactionImpl>) -> TransactionResult
): TransactionResult = when (this) {
    is TransactionWriteResult.Written -> onWritten(transactions)
    TransactionWriteResult.InsufficientFunds -> onInsufficientFunds
    TransactionWriteResult.UnknownAccountOrCurrency ->
        TransactionResult.DatabaseError(TransactionErrors.unknownAccountOrCurrency())

    is TransactionWriteResult.InvalidAmount -> TransactionResult.DatabaseError(error)

    is TransactionWriteResult.CurrencyDisabled -> TransactionResult.CurrencyDisabled(currencyName)

    is TransactionWriteResult.TransfersLocked -> TransactionResult.TransfersLocked(currencyName)

    is TransactionWriteResult.IdentifierConflict ->
        TransactionResult.DatabaseError(TransactionErrors.identifierConflict(identifier))

    is TransactionWriteResult.ConstraintViolation ->
        TransactionResult.DatabaseError(TransactionErrors.constraintViolation(violation))
}

private inline fun TransactionWriteResult.asPendingResult(
    onInsufficientFunds: PendingTransactionResult,
    onWritten: (List<TransactionImpl>) -> PendingTransactionResult
): PendingTransactionResult = when (this) {
    is TransactionWriteResult.Written -> onWritten(transactions)
    TransactionWriteResult.InsufficientFunds -> onInsufficientFunds
    TransactionWriteResult.UnknownAccountOrCurrency -> PendingTransactionResult.InvalidRequest(
        TransactionErrors.unknownAccountOrCurrency()
    )

    is TransactionWriteResult.InvalidAmount -> PendingTransactionResult.InvalidRequest(error)

    is TransactionWriteResult.CurrencyDisabled ->
        PendingTransactionResult.CurrencyDisabled(currencyName)

    is TransactionWriteResult.TransfersLocked ->
        PendingTransactionResult.TransfersLocked(currencyName)

    is TransactionWriteResult.IdentifierConflict -> PendingTransactionResult.InvalidRequest(
        TransactionErrors.identifierConflict(identifier)
    )

    is TransactionWriteResult.ConstraintViolation -> PendingTransactionResult.InvalidRequest(
        TransactionErrors.constraintViolation(violation)
    )
}

/**
 * Maps the write of an external deposit for [reference]. An identifier conflict means the
 * reference was already used for a deposit with different data, since the identifier is derived
 * from the reference alone.
 */
internal fun TransactionWriteResult.asExternalDepositResult(
    reference: String
): ExternalDepositResult = when (this) {
    is TransactionWriteResult.Written -> if (replayed) {
        ExternalDepositResult.AlreadyCredited(transactions.single())
    } else {
        ExternalDepositResult.Credited(transactions.single())
    }

    is TransactionWriteResult.IdentifierConflict -> ExternalDepositResult.ReferenceConflict(reference)

    TransactionWriteResult.UnknownAccountOrCurrency ->
        ExternalDepositResult.InvalidRequest(TransactionErrors.unknownAccountOrCurrency())

    is TransactionWriteResult.InvalidAmount -> ExternalDepositResult.InvalidRequest(error)

    // External deposits bypass the disabled state and never debit or transfer; these outcomes
    // can only result from a programming error and are reported as such.
    TransactionWriteResult.InsufficientFunds,
    is TransactionWriteResult.CurrencyDisabled,
    is TransactionWriteResult.TransfersLocked ->
        ExternalDepositResult.DatabaseError(TransactionErrors.unexpectedWriteOutcome(this))

    is TransactionWriteResult.ConstraintViolation ->
        ExternalDepositResult.DatabaseError(TransactionErrors.constraintViolation(violation))
}
