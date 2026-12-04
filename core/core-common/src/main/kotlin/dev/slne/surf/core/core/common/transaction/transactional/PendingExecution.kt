package dev.slne.surf.core.core.common.transaction.transactional

import dev.slne.surf.core.api.transaction.PendingTransactionResult
import dev.slne.surf.core.api.transaction.Transaction
import dev.slne.surf.core.api.transaction.TransactionCommitResult
import dev.slne.surf.core.api.transaction.TransactionRollbackResult
import dev.slne.surf.core.api.transaction.transactional.PendingExecutionDecision
import dev.slne.surf.core.api.transaction.transactional.PendingExecutionResult
import dev.slne.surf.core.api.transaction.transactional.PendingLifecycleFailure
import dev.slne.surf.core.api.transaction.transactional.PendingRollbackPolicy
import dev.slne.surf.api.core.util.logger
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException

private val log = logger()

suspend fun <T> executePendingReservation(
    reservation: PendingTransactionResult,
    rollbackOn: PendingRollbackPolicy,
    block: suspend (UUID) -> T,
    commit: suspend (Transaction) -> TransactionCommitResult,
    rollback: suspend (Transaction) -> TransactionRollbackResult
): PendingExecutionResult<T> = executePendingReservationDecision(
    reservation = reservation,
    rollbackOn = rollbackOn,
    block = { identifier ->
        PendingExecutionDecision.Commit(block(identifier))
    },
    commit = commit,
    rollback = rollback
)

suspend fun <T> executePendingReservationDecision(
    reservation: PendingTransactionResult,
    rollbackOn: PendingRollbackPolicy,
    block: suspend (UUID) -> PendingExecutionDecision<T>,
    commit: suspend (Transaction) -> TransactionCommitResult,
    rollback: suspend (Transaction) -> TransactionRollbackResult
): PendingExecutionResult<T> {
    val pending = when (reservation) {
        is PendingTransactionResult.Created -> reservation.transaction
        is PendingTransactionResult.TransferCreated -> reservation.senderTransaction
        else -> return PendingExecutionResult.ReservationFailed(reservation)
    }

    val decision = try {
        block(pending.identifier)
    } catch (cause: Throwable) {
        cause.rethrowIfCancellationOrFatal()
        if (!rollbackOn.shouldRollback(cause)) {
            throw cause
        }

        val rollbackResult = try {
            rollback(pending)
        } catch (rollbackCause: Throwable) {
            rollbackCause.rethrowIfCancellationOrFatal()
            return PendingExecutionResult.ExternalFailureRollbackFailed(
                cause = cause,
                transaction = pending,
                failure = PendingLifecycleFailure.Thrown(rollbackCause)
            )
        }

        return when (rollbackResult) {
            is TransactionRollbackResult.RolledBack ->
                PendingExecutionResult.ExternalFailureRolledBack(
                    cause,
                    rollbackResult.transaction
                )

            is TransactionRollbackResult.AlreadyRolledBack ->
                PendingExecutionResult.ExternalFailureRolledBack(
                    cause,
                    rollbackResult.transaction
                )

            else -> PendingExecutionResult.ExternalFailureRollbackFailed(
                cause = cause,
                transaction = pending,
                failure = PendingLifecycleFailure.TypedResult(rollbackResult)
            )
        }
    }

    return when (decision) {
        is PendingExecutionDecision.Commit -> commit(
            pending = pending,
            value = decision.value,
            commit = commit
        )

        is PendingExecutionDecision.Rollback -> rollback(
            pending = pending,
            value = decision.value,
            rollback = rollback
        )
    }
}

private suspend fun <T> commit(
    pending: Transaction,
    value: T,
    commit: suspend (Transaction) -> TransactionCommitResult
): PendingExecutionResult<T> {
    val commitResult = try {
        commit(pending)
    } catch (cause: Throwable) {
        cause.rethrowIfCancellationOrFatal()
        return commitFailed(value, pending, PendingLifecycleFailure.Thrown(cause))
    }

    return when (commitResult) {
        is TransactionCommitResult.Committed ->
            PendingExecutionResult.Completed(value, commitResult.transaction)

        is TransactionCommitResult.AlreadyCommitted ->
            PendingExecutionResult.Completed(value, commitResult.transaction)

        else -> commitFailed(value, pending, PendingLifecycleFailure.TypedResult(commitResult))
    }
}

/**
 * The block succeeded but its reservation was not committed: usually the external operation
 * happened without the charge. Logged here as well, since callers often only check for success.
 */
private fun <T> commitFailed(
    value: T,
    pending: Transaction,
    failure: PendingLifecycleFailure<TransactionCommitResult>
): PendingExecutionResult.CommitFailed<T> {
    val log = log.atSevere()
    if (failure is PendingLifecycleFailure.Thrown) log.withCause(failure.cause)
    log.log(
        "Reservation %s over %s was not committed after its block succeeded: %s",
        pending.identifier, pending.amount.toPlainString(), failure
    )
    return PendingExecutionResult.CommitFailed(value, pending, failure)
}

private suspend fun <T> rollback(
    pending: Transaction,
    value: T,
    rollback: suspend (Transaction) -> TransactionRollbackResult
): PendingExecutionResult<T> {
    val rollbackResult = try {
        rollback(pending)
    } catch (cause: Throwable) {
        cause.rethrowIfCancellationOrFatal()
        return PendingExecutionResult.RollbackFailed(
            value,
            pending,
            PendingLifecycleFailure.Thrown(cause)
        )
    }

    return when (rollbackResult) {
        is TransactionRollbackResult.RolledBack ->
            PendingExecutionResult.RolledBack(value, rollbackResult.transaction)

        is TransactionRollbackResult.AlreadyRolledBack ->
            PendingExecutionResult.RolledBack(value, rollbackResult.transaction)

        else -> PendingExecutionResult.RollbackFailed(
            value,
            pending,
            PendingLifecycleFailure.TypedResult(rollbackResult)
        )
    }
}

private fun Throwable.rethrowIfCancellationOrFatal() {
    if (this is CancellationException || isFatalJvmError()) {
        throw this
    }
}

@Suppress("DEPRECATION", "removal") // ThreadDeath is deprecated
private fun Throwable.isFatalJvmError(): Boolean =
    this is VirtualMachineError || this is LinkageError || this is ThreadDeath
