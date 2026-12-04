package dev.slne.surf.core.api.transaction

import dev.slne.surf.core.api.transaction.account.Account
import dev.slne.surf.core.api.transaction.currency.Currency
import dev.slne.surf.core.api.transaction.data.TransactionData
import org.jetbrains.annotations.ApiStatus
import org.jetbrains.annotations.Unmodifiable
import java.math.BigDecimal
import java.time.Instant
import java.util.*

/**
 * Represents a single transaction within the transaction system.
 *
 * A [Transaction] describes the transfer of a monetary [amount] in a specific
 * [currency], including optional sender and receiver accounts, metadata, and
 * configuration flags.
 */
@ApiStatus.NonExtendable
public interface Transaction {

    /**
     * The unique identifier of this transaction.
     */
    public val identifier: UUID

    /**
     * The UUID of the entity that initiated this transaction.
     *
     * May be `null` if the transaction is system-initiated.
     */
    public val initiator: UUID?

    /**
     * The counterparty of a transfer: on the sender side the account that receives the amount, on
     * the receiver side the account it comes from.
     *
     * This is `null` for deposits and withdrawals, which have no counterparty.
     */
    public val senderAccountId: UUID?

    /**
     * The account this row books [amount] on, for every kind of transaction: a deposit adds a
     * positive amount, a withdrawal and the sender side of a transfer a negative one.
     *
     * Despite the name it is never `null` for a booking and, on the sender side of a transfer,
     * it is the sender's account.
     */
    public val receiverAccountId: UUID?

    /**
     * The currency used in this transaction.
     */
    public val currency: Currency

    /**
     * The monetary amount of this transaction.
     */
    public val amount: BigDecimal

    /**
     * Whether the minimum currency amount check was ignored for this transaction.
     */
    public val ignoreMinimumAmount: Boolean

    /**
     * The durable lifecycle state of this transaction snapshot.
     *
     * Transaction objects are immutable. Use [refresh] to obtain a newer snapshot after another
     * process may have committed, rolled back, or expired the transaction.
     */
    public val state: TransactionState

    /**
     * The absolute expiration time of a pending reservation.
     *
     * This is `null` for immediate and legacy committed transactions. Expiration is enforced by the
     * database-backed service even when cleanup has not yet changed [state] to
     * [TransactionState.EXPIRED].
     */
    public val expiresAt: Instant?

    /**
     * Additional immutable metadata associated with this transaction.
     */
    public val data: @Unmodifiable Set<TransactionData>

    /**
     * Resolves and returns the receiver account of this transaction.
     *
     * @return the receiver account, or `null` if none exists or it cannot be resolved
     */
    public suspend fun receiverAccount(): Account?

    /**
     * Resolves and returns the sender account of this transaction.
     *
     * @return the sender account, or `null` if none exists or it cannot be resolved
     */
    public suspend fun senderAccount(): Account?

    /**
     * Commits this persisted pending transaction.
     *
     * For a transfer, invoking this method on either side commits both sides atomically. Repeating
     * the call is safe and returns [TransactionCommitResult.AlreadyCommitted] once committed.
     * Exceptions raised by the authoritative microservice or the RPC transport are propagated.
     */
    public suspend fun commit(): TransactionCommitResult

    /**
     * Rolls back this persisted pending financial transaction and releases its reservation.
     *
     * This does not delete the audit record and is not the same operation as rolling back a database
     * transaction. For a transfer, invoking this method on either side rolls back both sides
     * atomically. Exceptions raised by the authoritative microservice or the RPC transport are
     * propagated.
     */
    public suspend fun rollback(): TransactionRollbackResult

    /**
     * Loads the current immutable state of this transaction from the authoritative service.
     *
     * This method never mutates the current object. Exceptions raised by the authoritative
     * microservice or the RPC transport are propagated.
     *
     * @return the current transaction snapshot, or `null` if it no longer exists
     */
    public suspend fun refresh(): Transaction?
}
