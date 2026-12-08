package dev.slne.surf.core.api.transaction

import kotlinx.serialization.Serializable

/**
 * The typed result of committing a persisted pending financial transaction.
 */
@Serializable
public sealed class TransactionCommitResult {

    /** The pending transaction was atomically committed. [transaction] is the committed snapshot. */
    @Serializable
    public data class Committed(val transaction: Transaction) : TransactionCommitResult()

    /**
     * The transaction was already committed; the requested final state is already durable.
     * [transaction] is the current snapshot.
     */
    @Serializable
    public data class AlreadyCommitted(val transaction: Transaction) : TransactionCommitResult()

    /** The [transaction] was already rolled back and cannot be committed. */
    @Serializable
    public data class RolledBack(val transaction: Transaction) : TransactionCommitResult()

    /** The [transaction] expired before commit and cannot be committed. */
    @Serializable
    public data class Expired(val transaction: Transaction) : TransactionCommitResult()

    /** No transaction with the requested identifier exists. */
    @Serializable
    public data object NotFound : TransactionCommitResult()

    /** The [transaction] had a state that is not valid for this transition. */
    @Serializable
    public data class InvalidState(val transaction: Transaction) : TransactionCommitResult()
}
