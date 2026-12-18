package dev.slne.surf.core.api.transaction

import dev.slne.surf.api.core.util.objectSetOf
import dev.slne.surf.core.api.transaction.account.Account
import dev.slne.surf.core.api.transaction.account.result.AccountCreationResult
import dev.slne.surf.core.api.transaction.currency.Currency
import dev.slne.surf.core.api.transaction.currency.CurrencyDisabledException
import dev.slne.surf.core.api.transaction.data.TransactionData
import dev.slne.surf.core.api.transaction.transactional.PendingExecutionDecision
import dev.slne.surf.core.api.transaction.transactional.PendingExecutionResult
import dev.slne.surf.core.api.transaction.transactional.PendingRollbackPolicy
import java.math.BigDecimal
import java.util.*
import kotlin.time.Duration

/**
 * What a single player has and can do in the transaction feature. See [SurfTransactionApi].
 *
 * Every booking uses the player's default account and the player as initiator.
 *
 * ```kotlin
 * val coins = SurfTransactionApi.defaultCurrency
 * val balance = surfPlayer.balance(coins)
 * surfPlayer.deposit(100.toBigDecimal(), coins)
 * ```
 */
public interface TransactionCapability {
    public val uuid: UUID

    /** The default account of this player; it is created if it does not exist. */
    public suspend fun defaultAccount(): Account = SurfTransactionApi.defaultAccount(uuid)

    /** All accounts this player owns. */
    public suspend fun accounts(): Set<Account> = SurfTransactionApi.findAccountsByOwner(uuid)

    /** Creates an account called [name] owned by this player. */
    public suspend fun createAccount(name: String): AccountCreationResult =
        SurfTransactionApi.createAccount(uuid, name)

    /**
     * The balance of this player's default account in [currency].
     *
     * @param ignoreDisabled whether to query when [currency] is disabled instead of throwing
     *   [CurrencyDisabledException]
     */
    public suspend fun balance(currency: Currency, ignoreDisabled: Boolean = false): BigDecimal =
        SurfTransactionApi.balance(defaultAccount(), currency, ignoreDisabled)

    /**
     * The locally cached balance of this player's default account in [currency], or `null` while
     * it is not cached yet. See [SurfTransactionApi.cachedBalance].
     */
    public fun cachedBalance(currency: Currency, ignoreDisabled: Boolean = false): BigDecimal? =
        SurfTransactionApi.cachedBalance(uuid, currency, ignoreDisabled)

    /**
     * Deposits [amount] of [currency] into this player's default account. See
     * [SurfTransactionApi.deposit] for [identifier].
     */
    public suspend fun deposit(
        amount: BigDecimal,
        currency: Currency,
        ignoreMinimum: Boolean = false,
        vararg additionalData: TransactionData,
        ignoreDisabled: Boolean = false,
        identifier: UUID = UUID.randomUUID()
    ): TransactionResult = SurfTransactionApi.deposit(
        defaultAccount(),
        uuid,
        amount,
        currency,
        ignoreMinimum,
        *additionalData,
        ignoreDisabled = ignoreDisabled,
        identifier = identifier
    )

    /**
     * Withdraws [amount] of [currency] from this player's default account. See
     * [SurfTransactionApi.withdraw] for [identifier].
     */
    public suspend fun withdraw(
        amount: BigDecimal,
        currency: Currency,
        ignoreMinimum: Boolean = false,
        vararg additionalData: TransactionData,
        ignoreDisabled: Boolean = false,
        identifier: UUID = UUID.randomUUID()
    ): TransactionResult = SurfTransactionApi.withdraw(
        defaultAccount(),
        uuid,
        amount,
        currency,
        ignoreMinimum,
        *additionalData,
        ignoreDisabled = ignoreDisabled,
        identifier = identifier
    )

    /**
     * Transfers [amount] of [currency] from this player's default account to [receiver]. See
     * [SurfTransactionApi.transfer] for [identifier].
     */
    public suspend fun transfer(
        amount: BigDecimal,
        currency: Currency,
        receiver: Account,
        ignoreSenderMinimum: Boolean = false,
        ignoreReceiverMinimum: Boolean = false,
        additionalSenderData: Set<TransactionData> = objectSetOf(),
        additionalReceiverData: Set<TransactionData> = objectSetOf(),
        ignoreDisabled: Boolean = false,
        identifier: UUID = UUID.randomUUID()
    ): TransactionResult = SurfTransactionApi.transfer(
        uuid,
        defaultAccount(),
        amount,
        currency,
        receiver,
        ignoreSenderMinimum,
        ignoreReceiverMinimum,
        additionalSenderData,
        additionalReceiverData,
        ignoreDisabled,
        identifier
    )

    // The 3.0.x signatures of the bookings above, before `identifier` was added, kept so plugins
    // compiled against 3.0.x still link (see SurfTransactionApi, "binary compatibility").
    // Written by hand because `@IntroducedAt` is rejected on non-final (interface) functions.

    @Deprecated("Binary compatibility with 3.0.x", level = DeprecationLevel.HIDDEN)
    public suspend fun deposit(
        amount: BigDecimal,
        currency: Currency,
        ignoreMinimum: Boolean = false,
        vararg additionalData: TransactionData,
        ignoreDisabled: Boolean = false
    ): TransactionResult = deposit(
        amount,
        currency,
        ignoreMinimum,
        *additionalData,
        ignoreDisabled = ignoreDisabled,
        identifier = UUID.randomUUID()
    )

    @Deprecated("Binary compatibility with 3.0.x", level = DeprecationLevel.HIDDEN)
    public suspend fun withdraw(
        amount: BigDecimal,
        currency: Currency,
        ignoreMinimum: Boolean = false,
        vararg additionalData: TransactionData,
        ignoreDisabled: Boolean = false
    ): TransactionResult = withdraw(
        amount,
        currency,
        ignoreMinimum,
        *additionalData,
        ignoreDisabled = ignoreDisabled,
        identifier = UUID.randomUUID()
    )

    @Deprecated("Binary compatibility with 3.0.x", level = DeprecationLevel.HIDDEN)
    public suspend fun transfer(
        amount: BigDecimal,
        currency: Currency,
        receiver: Account,
        ignoreSenderMinimum: Boolean = false,
        ignoreReceiverMinimum: Boolean = false,
        additionalSenderData: Set<TransactionData> = objectSetOf(),
        additionalReceiverData: Set<TransactionData> = objectSetOf(),
        ignoreDisabled: Boolean = false
    ): TransactionResult = transfer(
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

    /** Creates a pending deposit into this player's default account. */
    public suspend fun beginDeposit(
        amount: BigDecimal,
        currency: Currency,
        timeout: Duration = PendingTransactions.DEFAULT_TIMEOUT,
        ignoreMinimum: Boolean = false,
        vararg additionalData: TransactionData,
        ignoreDisabled: Boolean = false
    ): PendingTransactionResult = SurfTransactionApi.beginDeposit(
        defaultAccount(),
        uuid,
        amount,
        currency,
        timeout,
        ignoreMinimum,
        *additionalData,
        ignoreDisabled = ignoreDisabled
    )

    /** Creates a pending withdrawal from this player's default account and reserves its funds. */
    public suspend fun beginWithdrawal(
        amount: BigDecimal,
        currency: Currency,
        timeout: Duration = PendingTransactions.DEFAULT_TIMEOUT,
        ignoreMinimum: Boolean = false,
        vararg additionalData: TransactionData,
        ignoreDisabled: Boolean = false
    ): PendingTransactionResult = SurfTransactionApi.beginWithdrawal(
        defaultAccount(),
        uuid,
        amount,
        currency,
        timeout,
        ignoreMinimum,
        *additionalData,
        ignoreDisabled = ignoreDisabled
    )

    /** Creates a pending transfer from this player's default account to [receiver]. */
    public suspend fun beginTransfer(
        amount: BigDecimal,
        currency: Currency,
        receiver: Account,
        timeout: Duration = PendingTransactions.DEFAULT_TIMEOUT,
        ignoreSenderMinimum: Boolean = false,
        ignoreReceiverMinimum: Boolean = false,
        additionalSenderData: Set<TransactionData> = objectSetOf(),
        additionalReceiverData: Set<TransactionData> = objectSetOf(),
        ignoreDisabled: Boolean = false
    ): PendingTransactionResult = SurfTransactionApi.beginTransfer(
        uuid,
        defaultAccount(),
        amount,
        currency,
        receiver,
        timeout,
        ignoreSenderMinimum,
        ignoreReceiverMinimum,
        additionalSenderData,
        additionalReceiverData,
        ignoreDisabled
    )

    /** [SurfTransactionApi.withPendingDeposit] on this player's default account. */
    public suspend fun <T> withPendingDeposit(
        amount: BigDecimal,
        currency: Currency,
        timeout: Duration = PendingTransactions.DEFAULT_TIMEOUT,
        ignoreMinimum: Boolean = false,
        additionalData: Set<TransactionData> = objectSetOf(),
        rollbackOn: PendingRollbackPolicy = PendingRollbackPolicy.Never,
        ignoreDisabled: Boolean = false,
        block: suspend (UUID) -> T
    ): PendingExecutionResult<T> = SurfTransactionApi.withPendingDeposit(
        account = defaultAccount(),
        initiator = uuid,
        amount = amount,
        currency = currency,
        timeout = timeout,
        ignoreMinimum = ignoreMinimum,
        additionalData = additionalData,
        rollbackOn = rollbackOn,
        ignoreDisabled = ignoreDisabled,
        block = block
    )

    /** [SurfTransactionApi.withPendingWithdrawal] on this player's default account. */
    public suspend fun <T> withPendingWithdrawal(
        amount: BigDecimal,
        currency: Currency,
        timeout: Duration = PendingTransactions.DEFAULT_TIMEOUT,
        ignoreMinimum: Boolean = false,
        additionalData: Set<TransactionData> = objectSetOf(),
        rollbackOn: PendingRollbackPolicy = PendingRollbackPolicy.Never,
        ignoreDisabled: Boolean = false,
        block: suspend (UUID) -> T
    ): PendingExecutionResult<T> = SurfTransactionApi.withPendingWithdrawal(
        account = defaultAccount(),
        initiator = uuid,
        amount = amount,
        currency = currency,
        timeout = timeout,
        ignoreMinimum = ignoreMinimum,
        additionalData = additionalData,
        rollbackOn = rollbackOn,
        ignoreDisabled = ignoreDisabled,
        block = block
    )

    /** [SurfTransactionApi.withPendingTransfer] from this player's default account. */
    public suspend fun <T> withPendingTransfer(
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
    ): PendingExecutionResult<T> = SurfTransactionApi.withPendingTransfer(
        initiator = uuid,
        sender = defaultAccount(),
        amount = amount,
        currency = currency,
        receiver = receiver,
        timeout = timeout,
        ignoreSenderMinimum = ignoreSenderMinimum,
        ignoreReceiverMinimum = ignoreReceiverMinimum,
        additionalSenderData = additionalSenderData,
        additionalReceiverData = additionalReceiverData,
        rollbackOn = rollbackOn,
        ignoreDisabled = ignoreDisabled,
        block = block
    )

    /** [SurfTransactionApi.withPendingDepositDecision] on this player's default account. */
    public suspend fun <T> withPendingDepositDecision(
        amount: BigDecimal,
        currency: Currency,
        timeout: Duration = PendingTransactions.DEFAULT_TIMEOUT,
        ignoreMinimum: Boolean = false,
        additionalData: Set<TransactionData> = objectSetOf(),
        rollbackOn: PendingRollbackPolicy = PendingRollbackPolicy.Never,
        ignoreDisabled: Boolean = false,
        block: suspend (UUID) -> PendingExecutionDecision<T>
    ): PendingExecutionResult<T> = SurfTransactionApi.withPendingDepositDecision(
        account = defaultAccount(),
        initiator = uuid,
        amount = amount,
        currency = currency,
        timeout = timeout,
        ignoreMinimum = ignoreMinimum,
        additionalData = additionalData,
        rollbackOn = rollbackOn,
        ignoreDisabled = ignoreDisabled,
        block = block
    )

    /** [SurfTransactionApi.withPendingWithdrawalDecision] on this player's default account. */
    public suspend fun <T> withPendingWithdrawalDecision(
        amount: BigDecimal,
        currency: Currency,
        timeout: Duration = PendingTransactions.DEFAULT_TIMEOUT,
        ignoreMinimum: Boolean = false,
        additionalData: Set<TransactionData> = objectSetOf(),
        rollbackOn: PendingRollbackPolicy = PendingRollbackPolicy.Never,
        ignoreDisabled: Boolean = false,
        block: suspend (UUID) -> PendingExecutionDecision<T>
    ): PendingExecutionResult<T> = SurfTransactionApi.withPendingWithdrawalDecision(
        account = defaultAccount(),
        initiator = uuid,
        amount = amount,
        currency = currency,
        timeout = timeout,
        ignoreMinimum = ignoreMinimum,
        additionalData = additionalData,
        rollbackOn = rollbackOn,
        ignoreDisabled = ignoreDisabled,
        block = block
    )

    /** [SurfTransactionApi.withPendingTransferDecision] from this player's default account. */
    public suspend fun <T> withPendingTransferDecision(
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
    ): PendingExecutionResult<T> = SurfTransactionApi.withPendingTransferDecision(
        initiator = uuid,
        sender = defaultAccount(),
        amount = amount,
        currency = currency,
        receiver = receiver,
        timeout = timeout,
        ignoreSenderMinimum = ignoreSenderMinimum,
        ignoreReceiverMinimum = ignoreReceiverMinimum,
        additionalSenderData = additionalSenderData,
        additionalReceiverData = additionalReceiverData,
        rollbackOn = rollbackOn,
        ignoreDisabled = ignoreDisabled,
        block = block
    )
}
