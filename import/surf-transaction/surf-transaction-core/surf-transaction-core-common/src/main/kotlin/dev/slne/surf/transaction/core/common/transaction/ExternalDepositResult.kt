package dev.slne.surf.transaction.core.common.transaction

import dev.slne.surf.api.core.util.SerializableError
import kotlinx.serialization.Serializable

/**
 * Outcome of an idempotent external deposit (see [ExternalDeposits]).
 */
@Serializable
sealed class ExternalDepositResult {

    /** The deposit was credited now. */
    @Serializable
    data class Credited(val transaction: TransactionImpl) : ExternalDepositResult()

    /** A deposit with the same reference and data was credited before; nothing changed. */
    @Serializable
    data class AlreadyCredited(val transaction: TransactionImpl) : ExternalDepositResult()

    /**
     * The reference was already used for a deposit with a different account, currency or amount;
     * nothing changed.
     */
    @Serializable
    data class ReferenceConflict(val reference: String) : ExternalDepositResult()

    /** The request was invalid (reference, amount, account or currency); nothing changed. */
    @Serializable
    data class InvalidRequest(val cause: SerializableError) : ExternalDepositResult()

    /** An unexpected database error occurred; the deposit may be retried with the same reference. */
    @Serializable
    data class DatabaseError(val cause: SerializableError) : ExternalDepositResult()
}
