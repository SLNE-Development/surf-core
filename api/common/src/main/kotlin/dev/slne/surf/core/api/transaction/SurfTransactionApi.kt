package dev.slne.surf.core.api.transaction

import dev.slne.surf.api.core.util.objectSetOf
import dev.slne.surf.core.api.feature.requiredFeatureService
import dev.slne.surf.core.api.transaction.account.Account
import dev.slne.surf.core.api.transaction.account.result.AccountCreationResult
import dev.slne.surf.core.api.transaction.account.result.AccountDeleteResult
import dev.slne.surf.core.api.transaction.currency.Currency
import dev.slne.surf.core.api.transaction.currency.CurrencyDisabledException
import dev.slne.surf.core.api.transaction.data.TransactionData
import dev.slne.surf.core.api.transaction.transactional.PendingExecutionDecision
import dev.slne.surf.core.api.transaction.transactional.PendingExecutionResult
import dev.slne.surf.core.api.transaction.transactional.PendingRollbackPolicy
import java.math.BigDecimal
import java.util.*
import kotlin.time.Duration

private val instance = requiredFeatureService<SurfTransactionApi>("transaction")

/**
 * Entry point to currencies, accounts, balances and transactions.
 *
 * Everything about a single player (their default account, balance, deposits, withdrawals,
 * transfers and pending reservations) is also available through [TransactionCapability].
 *
 * Immediate operations return [TransactionResult]; pending workflows return
 * [PendingTransactionResult] or [PendingExecutionResult]. Pending creation and explicit lifecycle
 * calls go over RabbitMQ RPC and propagate microservice or transport exceptions. A creation timeout
 * is exposed as [PendingReservationTimeoutException] so its generated identifiers remain available
 * for reconciliation; an immediate booking whose answer is lost throws
 * [TransactionOutcomeUnknownException] for the same reason, and takes an `identifier` so it can
 * be repeated safely. Once an automatic `withPending*` block has run, commit and rollback
 * exceptions are retained in [PendingExecutionResult] so the external and financial outcomes can
 * be reconciled together.
 *
 * Amounts are always positive; the operation gives the direction (`withdraw` debits, `deposit`
 * credits). An amount that is zero or negative, has more fractional digits than
 * [Currency.scale] allows ([dev.slne.surf.core.api.transaction.currency.CurrencyScale.fractionDigits])
 * or exceeds its maximum is rejected, never rounded or sign-corrected: immediate operations return
 * [TransactionResult.DatabaseError], pending ones [PendingTransactionResult.InvalidRequest], both
 * with the error type `INVALID_AMOUNT`.
 *
 * ```kotlin
 * val coins = SurfTransactionApi.defaultCurrency
 * val result = SurfTransactionApi.deposit(account, initiator, 100.toBigDecimal(), coins)
 * ```
 */
public interface SurfTransactionApi {

    // ---------------------------------------------------------------- currencies

    /** The default currency of the network; it is always enabled. */
    public val defaultCurrency: Currency

    /** All registered currencies, including disabled ones. */
    public val currencies: Set<Currency>

    /** All registered currencies that are [Currency.enabled]. */
    public val enabledCurrencies: Set<Currency>

    /** The currency with the technical [name] (case-insensitive), or `null`. */
    public fun findCurrency(name: String): Currency?

    // ---------------------------------------------------------------- accounts

    /** The account with the unique id [accountId], or `null`. */
    public suspend fun findAccount(accountId: UUID): Account?

    /** The account called [name], or `null`. */
    public suspend fun findAccountByName(name: String): Account?

    /** The default account of the player identified by [uuid]; it is created if it does not exist. */
    public suspend fun defaultAccount(uuid: UUID): Account

    /** All accounts owned by the player identified by [owner]. */
    public suspend fun findAccountsByOwner(owner: UUID): Set<Account>

    /** Creates an account called [name] owned by [owner]. */
    public suspend fun createAccount(owner: UUID, name: String): AccountCreationResult

    /**
     * Deletes [account]. Default accounts and accounts that transactions were booked on cannot be
     * deleted ([AccountDeleteResult.HAS_TRANSACTIONS]): the ledger keeps every booking.
     */
    public suspend fun deleteAccount(account: Account): AccountDeleteResult

    // ---------------------------------------------------------------- balances

    /**
     * The current balance of [account] in [currency].
     *
     * @param ignoreDisabled whether to query when [currency] is disabled instead of throwing
     *   [CurrencyDisabledException]
     */
    public suspend fun balance(
        account: Account,
        currency: Currency,
        ignoreDisabled: Boolean = false
    ): BigDecimal

    /**
     * The locally cached balance of the default account of the player identified by [uuid] in
     * [currency], without suspending.
     *
     * The cached balance is re-queried from the database whenever a transaction made on this
     * network changes it, when a reservation made on this server expires, and in the background
     * when it is read after being cached for more than 30 seconds (so it may lag that long behind
     * a change that was not announced). If it is not cached yet, loading starts in the background
     * and `null` is returned.
     *
     * @param ignoreDisabled whether to return the cached balance when [currency] is disabled
     *   instead of `null`
     */
    public fun cachedBalance(
        uuid: UUID,
        currency: Currency,
        ignoreDisabled: Boolean = false
    ): BigDecimal?

    // ---------------------------------------------------------------- immediate transactions

    /**
     * Deposits [amount] of [currency] into [account].
     *
     * @param initiator the entity initiating the transaction
     * @param ignoreMinimum has no effect: only bookings that take money are checked against
     *   [Currency.minimumAmount]
     * @param additionalData optional additional transaction metadata
     * @param ignoreDisabled whether to proceed when [currency] is disabled instead of returning
     *   [TransactionResult.CurrencyDisabled]
     * @param identifier the idempotency key of this booking: repeating the call with the same
     *   identifier and data books once and returns the stored result
     * @throws TransactionOutcomeUnknownException when the outcome is unknown (timeout, lost
     *   connection); reconcile with its identifiers
     */
    public suspend fun deposit(
        account: Account,
        initiator: UUID,
        amount: BigDecimal,
        currency: Currency,
        ignoreMinimum: Boolean = false,
        vararg additionalData: TransactionData,
        ignoreDisabled: Boolean = false,
        identifier: UUID = UUID.randomUUID()
    ): TransactionResult

    /**
     * Withdraws [amount] of [currency] from [account].
     *
     * @param initiator the entity initiating the transaction
     * @param ignoreMinimum whether the withdrawal may leave the balance below
     *   [Currency.minimumAmount]
     * @param additionalData optional additional transaction metadata
     * @param ignoreDisabled whether to proceed when [currency] is disabled instead of returning
     *   [TransactionResult.CurrencyDisabled]
     * @param identifier the idempotency key of this booking, see [deposit]
     * @throws TransactionOutcomeUnknownException when the outcome is unknown (timeout, lost
     *   connection); reconcile with its identifiers
     */
    public suspend fun withdraw(
        account: Account,
        initiator: UUID,
        amount: BigDecimal,
        currency: Currency,
        ignoreMinimum: Boolean = false,
        vararg additionalData: TransactionData,
        ignoreDisabled: Boolean = false,
        identifier: UUID = UUID.randomUUID()
    ): TransactionResult

    /**
     * Transfers [amount] of [currency] from [sender] to [receiver] as one transactional operation.
     *
     * Fails with [TransactionResult.TransfersLocked] when [Currency.transferable] is `false`.
     *
     * @param initiator the entity initiating the transaction
     * @param ignoreSenderMinimum whether the sender's currency minimum should be ignored
     * @param ignoreReceiverMinimum has no effect: the receiver only gains, and only bookings
     *   that take money are checked against [Currency.minimumAmount]
     * @param additionalSenderData additional transaction metadata for the sender side
     * @param additionalReceiverData additional transaction metadata for the receiver side
     * @param ignoreDisabled whether to proceed when [currency] is disabled instead of returning
     *   [TransactionResult.CurrencyDisabled]
     * @param identifier the idempotency key of this transfer and the identifier of its sender
     *   side (the receiver side's is derived from it), see [deposit]
     * @throws TransactionOutcomeUnknownException when the outcome is unknown (timeout, lost
     *   connection); reconcile with its identifiers
     */
    public suspend fun transfer(
        initiator: UUID,
        sender: Account,
        amount: BigDecimal,
        currency: Currency,
        receiver: Account,
        ignoreSenderMinimum: Boolean = false,
        ignoreReceiverMinimum: Boolean = false,
        additionalSenderData: Set<TransactionData> = objectSetOf(),
        additionalReceiverData: Set<TransactionData> = objectSetOf(),
        ignoreDisabled: Boolean = false,
        identifier: UUID = UUID.randomUUID()
    ): TransactionResult

    // ---------------------------------------------------------------- binary compatibility (3.0.x)
    //
    // The 3.0.x signatures of the immediate bookings, before `identifier` was added. Plugins
    // compiled against 3.0.x call exactly these methods (and their `$default` bridges); without
    // them they fail with NoSuchMethodError. Hidden from source: new code always resolves to the
    // overloads above. Each booking gets a fresh identifier, as in 3.0.x.
    // Written by hand because `@IntroducedAt` is rejected on non-final (interface) functions.

    @Deprecated("Binary compatibility with 3.0.x", level = DeprecationLevel.HIDDEN)
    public suspend fun deposit(
        account: Account,
        initiator: UUID,
        amount: BigDecimal,
        currency: Currency,
        ignoreMinimum: Boolean = false,
        vararg additionalData: TransactionData,
        ignoreDisabled: Boolean = false
    ): TransactionResult = deposit(
        account,
        initiator,
        amount,
        currency,
        ignoreMinimum,
        *additionalData,
        ignoreDisabled = ignoreDisabled,
        identifier = UUID.randomUUID()
    )

    @Deprecated("Binary compatibility with 3.0.x", level = DeprecationLevel.HIDDEN)
    public suspend fun withdraw(
        account: Account,
        initiator: UUID,
        amount: BigDecimal,
        currency: Currency,
        ignoreMinimum: Boolean = false,
        vararg additionalData: TransactionData,
        ignoreDisabled: Boolean = false
    ): TransactionResult = withdraw(
        account,
        initiator,
        amount,
        currency,
        ignoreMinimum,
        *additionalData,
        ignoreDisabled = ignoreDisabled,
        identifier = UUID.randomUUID()
    )

    @Deprecated("Binary compatibility with 3.0.x", level = DeprecationLevel.HIDDEN)
    public suspend fun transfer(
        initiator: UUID,
        sender: Account,
        amount: BigDecimal,
        currency: Currency,
        receiver: Account,
        ignoreSenderMinimum: Boolean = false,
        ignoreReceiverMinimum: Boolean = false,
        additionalSenderData: Set<TransactionData> = objectSetOf(),
        additionalReceiverData: Set<TransactionData> = objectSetOf(),
        ignoreDisabled: Boolean = false
    ): TransactionResult = transfer(
        initiator,
        sender,
        amount,
        currency,
        receiver,
        ignoreSenderMinimum,
        ignoreReceiverMinimum,
        additionalSenderData,
        additionalReceiverData,
        ignoreDisabled,
        UUID.randomUUID()
    )

    // ---------------------------------------------------------------- pending reservations

    /**
     * Creates a durable pending deposit into [account] that does not become spendable until commit.
     *
     * @param initiator the entity initiating the reservation
     * @param timeout the persistent reservation lifetime
     * @param ignoreMinimum whether to ignore the configured minimum balance check
     * @param additionalData immutable audit metadata
     * @param ignoreDisabled whether to proceed when [currency] is disabled instead of returning
     *   [PendingTransactionResult.CurrencyDisabled]
     */
    public suspend fun beginDeposit(
        account: Account,
        initiator: UUID,
        amount: BigDecimal,
        currency: Currency,
        timeout: Duration = PendingTransactions.DEFAULT_TIMEOUT,
        ignoreMinimum: Boolean = false,
        vararg additionalData: TransactionData,
        ignoreDisabled: Boolean = false
    ): PendingTransactionResult

    /**
     * Atomically creates a durable pending withdrawal from [account] and reserves the funds
     * immediately.
     *
     * @param initiator the entity initiating the reservation
     * @param timeout the persistent reservation lifetime
     * @param ignoreMinimum whether to ignore the configured minimum balance check
     * @param additionalData immutable audit metadata
     * @param ignoreDisabled whether to proceed when [currency] is disabled instead of returning
     *   [PendingTransactionResult.CurrencyDisabled]
     */
    public suspend fun beginWithdrawal(
        account: Account,
        initiator: UUID,
        amount: BigDecimal,
        currency: Currency,
        timeout: Duration = PendingTransactions.DEFAULT_TIMEOUT,
        ignoreMinimum: Boolean = false,
        vararg additionalData: TransactionData,
        ignoreDisabled: Boolean = false
    ): PendingTransactionResult

    /**
     * Atomically creates both sides of a durable pending transfer.
     *
     * The sender amount is reserved immediately while the receiver amount remains unavailable until
     * commit. A rollback releases the sender reservation without crediting the receiver.
     *
     * @param initiator the entity initiating the reservation
     * @param timeout the persistent reservation lifetime
     * @param ignoreSenderMinimum whether to ignore the sender minimum balance check
     * @param ignoreReceiverMinimum whether to ignore the receiver minimum balance check
     * @param additionalSenderData sender-side audit metadata
     * @param additionalReceiverData receiver-side audit metadata
     * @param ignoreDisabled whether to proceed when [currency] is disabled instead of returning
     *   [PendingTransactionResult.CurrencyDisabled]
     */
    public suspend fun beginTransfer(
        initiator: UUID,
        sender: Account,
        amount: BigDecimal,
        currency: Currency,
        receiver: Account,
        timeout: Duration = PendingTransactions.DEFAULT_TIMEOUT,
        ignoreSenderMinimum: Boolean = false,
        ignoreReceiverMinimum: Boolean = false,
        additionalSenderData: Set<TransactionData> = objectSetOf(),
        additionalReceiverData: Set<TransactionData> = objectSetOf(),
        ignoreDisabled: Boolean = false
    ): PendingTransactionResult

    /**
     * Reserves a deposit into [account], executes [block] and commits on normal completion.
     *
     * [block] is never invoked when reservation fails. A non-fatal exception matched by
     * [rollbackOn] triggers a rollback attempt. Unmatched exceptions, coroutine cancellation and
     * fatal JVM errors preserve the pending reservation and are rethrown. A commit failure after
     * [block] succeeds is returned and never followed by an automatic rollback. Use
     * [withPendingDepositDecision] when normal return values can also represent failure.
     *
     * @param block external operation receiving the stable transaction identifier
     */
    public suspend fun <T> withPendingDeposit(
        account: Account,
        initiator: UUID,
        amount: BigDecimal,
        currency: Currency,
        timeout: Duration = PendingTransactions.DEFAULT_TIMEOUT,
        ignoreMinimum: Boolean = false,
        additionalData: Set<TransactionData> = objectSetOf(),
        rollbackOn: PendingRollbackPolicy = PendingRollbackPolicy.Never,
        ignoreDisabled: Boolean = false,
        block: suspend (UUID) -> T
    ): PendingExecutionResult<T>

    /**
     * Reserves a withdrawal from [account], executes [block] and commits on normal completion.
     *
     * Same lifecycle rules as [withPendingDeposit]. Use [withPendingWithdrawalDecision] when normal
     * return values can also represent failure.
     *
     * @param block external operation receiving the stable transaction identifier
     */
    public suspend fun <T> withPendingWithdrawal(
        account: Account,
        initiator: UUID,
        amount: BigDecimal,
        currency: Currency,
        timeout: Duration = PendingTransactions.DEFAULT_TIMEOUT,
        ignoreMinimum: Boolean = false,
        additionalData: Set<TransactionData> = objectSetOf(),
        rollbackOn: PendingRollbackPolicy = PendingRollbackPolicy.Never,
        ignoreDisabled: Boolean = false,
        block: suspend (UUID) -> T
    ): PendingExecutionResult<T>

    /**
     * Reserves a transfer, executes [block] and commits both sides on normal completion.
     *
     * [block] receives the sender-side transaction identifier, which identifies the atomic
     * lifecycle of both transfer sides. Same lifecycle rules as [withPendingDeposit].
     *
     * @param block external operation receiving the sender transaction identifier
     */
    public suspend fun <T> withPendingTransfer(
        initiator: UUID,
        sender: Account,
        amount: BigDecimal,
        currency: Currency,
        receiver: Account,
        timeout: Duration = PendingTransactions.DEFAULT_TIMEOUT,
        ignoreSenderMinimum: Boolean = false,
        ignoreReceiverMinimum: Boolean = false,
        additionalSenderData: Set<TransactionData> = objectSetOf(),
        additionalReceiverData: Set<TransactionData> = objectSetOf(),
        rollbackOn: PendingRollbackPolicy = PendingRollbackPolicy.Never,
        ignoreDisabled: Boolean = false,
        block: suspend (UUID) -> T
    ): PendingExecutionResult<T>

    /**
     * Reserves a deposit into [account] and lets [block] select commit or rollback from its normal
     * return value.
     *
     * Intended for external APIs that report success through values (a Boolean, status enum or
     * sealed result) instead of throwing. The selected transition is executed exactly once.
     * Exceptions follow [rollbackOn]; unmatched exceptions, cancellation and fatal JVM errors
     * preserve the reservation and are rethrown.
     */
    public suspend fun <T> withPendingDepositDecision(
        account: Account,
        initiator: UUID,
        amount: BigDecimal,
        currency: Currency,
        timeout: Duration = PendingTransactions.DEFAULT_TIMEOUT,
        ignoreMinimum: Boolean = false,
        additionalData: Set<TransactionData> = objectSetOf(),
        rollbackOn: PendingRollbackPolicy = PendingRollbackPolicy.Never,
        ignoreDisabled: Boolean = false,
        block: suspend (UUID) -> PendingExecutionDecision<T>
    ): PendingExecutionResult<T>

    /**
     * Reserves a withdrawal from [account] and lets [block] select commit or rollback from its
     * normal return value (see [withPendingDepositDecision]). For a Boolean-returning API the block
     * can return `PendingExecutionDecision.fromBoolean(operation())`.
     */
    public suspend fun <T> withPendingWithdrawalDecision(
        account: Account,
        initiator: UUID,
        amount: BigDecimal,
        currency: Currency,
        timeout: Duration = PendingTransactions.DEFAULT_TIMEOUT,
        ignoreMinimum: Boolean = false,
        additionalData: Set<TransactionData> = objectSetOf(),
        rollbackOn: PendingRollbackPolicy = PendingRollbackPolicy.Never,
        ignoreDisabled: Boolean = false,
        block: suspend (UUID) -> PendingExecutionDecision<T>
    ): PendingExecutionResult<T>

    /**
     * Reserves a transfer and lets [block] select commit or rollback from its normal return value
     * (see [withPendingDepositDecision]). [block] receives the sender-side transaction identifier.
     */
    public suspend fun <T> withPendingTransferDecision(
        initiator: UUID,
        sender: Account,
        amount: BigDecimal,
        currency: Currency,
        receiver: Account,
        timeout: Duration = PendingTransactions.DEFAULT_TIMEOUT,
        ignoreSenderMinimum: Boolean = false,
        ignoreReceiverMinimum: Boolean = false,
        additionalSenderData: Set<TransactionData> = objectSetOf(),
        additionalReceiverData: Set<TransactionData> = objectSetOf(),
        rollbackOn: PendingRollbackPolicy = PendingRollbackPolicy.Never,
        ignoreDisabled: Boolean = false,
        block: suspend (UUID) -> PendingExecutionDecision<T>
    ): PendingExecutionResult<T>

    // ---------------------------------------------------------------- transactions

    /**
     * The current snapshot of the transaction [identifier], or `null` when it is unknown.
     *
     * This is the reconciliation entry point when a caller retained an identifier across a process
     * restart or received an indeterminate transport result.
     */
    public suspend fun findTransaction(identifier: UUID): Transaction?

    /**
     * Commits the pending transaction [identifier]; for a transfer, both sides atomically.
     * Repeating the call returns [TransactionCommitResult.AlreadyCommitted].
     */
    public suspend fun commitTransaction(identifier: UUID): TransactionCommitResult

    /**
     * Rolls back the pending transaction [identifier] and releases its reservation; for a
     * transfer, both sides atomically. The audit record is kept.
     */
    public suspend fun rollbackTransaction(identifier: UUID): TransactionRollbackResult

    public companion object : SurfTransactionApi by instance {
        public val INSTANCE: SurfTransactionApi get() = instance
    }
}
