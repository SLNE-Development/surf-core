package dev.slne.surf.core.core.client.transaction

import dev.slne.surf.api.core.util.SerializableError
import dev.slne.surf.core.api.transaction.PendingReservationTimeoutException
import dev.slne.surf.core.api.transaction.PendingTransactionResult
import dev.slne.surf.core.api.transaction.Transaction
import dev.slne.surf.core.api.transaction.TransactionCommitResult
import dev.slne.surf.core.api.transaction.TransactionResult
import dev.slne.surf.core.api.transaction.TransactionRollbackResult
import dev.slne.surf.core.api.transaction.account.Account
import dev.slne.surf.core.api.transaction.currency.Currency
import dev.slne.surf.core.api.transaction.currency.CurrencyDisabledException
import dev.slne.surf.core.api.transaction.data.TransactionData
import dev.slne.surf.core.core.client.transaction.account.ClientAccountService
import dev.slne.surf.core.core.client.transaction.balance.BalanceCache
import dev.slne.surf.core.core.client.transaction.currency.ClientCurrencyService
import dev.slne.surf.core.core.client.transaction.rpc.transactionRpcService
import dev.slne.surf.core.core.common.transaction.ExternalDepositResult
import dev.slne.surf.core.core.common.transaction.ExternalDeposits
import dev.slne.surf.core.core.common.transaction.TransactionAmounts
import dev.slne.surf.core.core.common.transaction.TransactionImpl
import dev.slne.surf.core.core.common.transaction.rpc.BalanceRequest
import dev.slne.surf.core.core.common.transaction.rpc.ExternalDepositRequest
import dev.slne.surf.core.api.transaction.TransactionOutcomeUnknownException
import dev.slne.surf.core.core.common.transaction.TransferIdentifiers
import java.math.BigDecimal
import java.util.*
import kotlin.time.Duration

/**
 * Transactions as seen by a client: validated locally against the cached currencies, then executed
 * by the microservice over [transactionRpcService].
 */
object ClientTransactionService {

    suspend fun beginDeposit(
        account: Account,
        initiator: UUID,
        amount: BigDecimal,
        currency: Currency,
        timeout: Duration,
        ignoreMinimum: Boolean,
        vararg additionalData: TransactionData,
        ignoreDisabled: Boolean
    ): PendingTransactionResult {
        if (!ignoreDisabled && isDisabled(currency)) {
            return PendingTransactionResult.CurrencyDisabled(currency.name)
        }
        invalidAmount(amount, currency)?.let { return PendingTransactionResult.InvalidRequest(it) }
        val timeoutMillis = timeout.timeoutMillisOrNull()
            ?: return PendingTransactionResult.InvalidTimeout
        val transaction = createTransaction(
            account = account,
            initiator = initiator,
            amount = amount,
            currency = currency,
            ignoreMinimum = ignoreMinimum,
            additionalData = additionalData.toSet(),
            ignoreDisabled = ignoreDisabled
        )

        return pendingRpcRequest(setOf(transaction.identifier)) {
            transactionRpcService.beginTransaction(transaction, timeoutMillis)
        }.also { BalanceCache.balancesChanged(it.transactions) }
    }

    suspend fun beginWithdrawal(
        account: Account,
        initiator: UUID,
        amount: BigDecimal,
        currency: Currency,
        timeout: Duration,
        ignoreMinimum: Boolean,
        vararg additionalData: TransactionData,
        ignoreDisabled: Boolean
    ): PendingTransactionResult {
        if (!ignoreDisabled && isDisabled(currency)) {
            return PendingTransactionResult.CurrencyDisabled(currency.name)
        }
        invalidAmount(amount, currency)?.let { return PendingTransactionResult.InvalidRequest(it) }
        val timeoutMillis = timeout.timeoutMillisOrNull()
            ?: return PendingTransactionResult.InvalidTimeout
        val transaction = createTransaction(
            account = account,
            initiator = initiator,
            amount = amount.negate(),
            currency = currency,
            ignoreMinimum = ignoreMinimum,
            additionalData = additionalData.toSet(),
            ignoreDisabled = ignoreDisabled
        )

        return pendingRpcRequest(setOf(transaction.identifier)) {
            transactionRpcService.beginTransaction(transaction, timeoutMillis)
        }.also { BalanceCache.balancesChanged(it.transactions) }
    }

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
    ): PendingTransactionResult {
        if (!ignoreDisabled && isDisabled(currency)) {
            return PendingTransactionResult.CurrencyDisabled(currency.name)
        }
        if (isTransferLocked(currency)) {
            return PendingTransactionResult.TransfersLocked(currency.name)
        }
        invalidAmount(amount, currency)?.let { return PendingTransactionResult.InvalidRequest(it) }
        val timeoutMillis = timeout.timeoutMillisOrNull()
            ?: return PendingTransactionResult.InvalidTimeout
        val (senderTransaction, receiverTransaction) = createTransferTransactions(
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

        return pendingRpcRequest(
            setOf(senderTransaction.identifier, receiverTransaction.identifier)
        ) {
            transactionRpcService.beginTransfer(senderTransaction, receiverTransaction, timeoutMillis)
        }.also { BalanceCache.balancesChanged(it.transactions) }
    }

    suspend fun deposit(
        account: Account,
        initiator: UUID,
        amount: BigDecimal,
        currency: Currency,
        ignoreMinimum: Boolean,
        vararg additionalData: TransactionData,
        ignoreDisabled: Boolean,
        identifier: UUID = UUID.randomUUID()
    ): TransactionResult {
        if (!ignoreDisabled && isDisabled(currency)) {
            return TransactionResult.CurrencyDisabled(currency.name)
        }
        invalidAmount(amount, currency)?.let { return TransactionResult.DatabaseError(it) }
        val transaction = createTransaction(
            account = account,
            initiator = initiator,
            amount = amount,
            currency = currency,
            ignoreMinimum = ignoreMinimum,
            additionalData = additionalData.toSet(),
            ignoreDisabled = ignoreDisabled,
            identifier = identifier
        )

        return immediateRpcRequest(setOf(transaction.identifier)) {
            transactionRpcService.createTransaction(transaction)
        }.also { BalanceCache.balancesChanged(it.transactions) }
    }

    suspend fun withdraw(
        account: Account,
        initiator: UUID,
        amount: BigDecimal,
        currency: Currency,
        ignoreMinimum: Boolean,
        vararg additionalData: TransactionData,
        ignoreDisabled: Boolean,
        identifier: UUID = UUID.randomUUID()
    ): TransactionResult {
        if (!ignoreDisabled && isDisabled(currency)) {
            return TransactionResult.CurrencyDisabled(currency.name)
        }
        invalidAmount(amount, currency)?.let { return TransactionResult.DatabaseError(it) }
        val transaction = createTransaction(
            account = account,
            initiator = initiator,
            amount = amount.negate(),
            currency = currency,
            ignoreMinimum = ignoreMinimum,
            additionalData = additionalData.toSet(),
            ignoreDisabled = ignoreDisabled,
            identifier = identifier
        )

        return immediateRpcRequest(setOf(transaction.identifier)) {
            transactionRpcService.createTransaction(transaction)
        }.also { BalanceCache.balancesChanged(it.transactions) }
    }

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
        ignoreDisabled: Boolean,
        identifier: UUID = UUID.randomUUID()
    ): TransactionResult {
        if (!ignoreDisabled && isDisabled(currency)) {
            return TransactionResult.CurrencyDisabled(currency.name)
        }
        if (isTransferLocked(currency)) {
            return TransactionResult.TransfersLocked(currency.name)
        }
        invalidAmount(amount, currency)?.let { return TransactionResult.DatabaseError(it) }
        val (senderTransaction, receiverTransaction) = createTransferTransactions(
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
            identifier
        )

        return immediateRpcRequest(setOf(senderTransaction.identifier, receiverTransaction.identifier)) {
            transactionRpcService.createTransfer(senderTransaction, receiverTransaction)
        }.also { BalanceCache.balancesChanged(it.transactions) }
    }

    suspend fun balance(
        account: Account,
        currency: Currency,
        ignoreDisabled: Boolean
    ): BigDecimal {
        if (!ignoreDisabled && isDisabled(currency)) throw CurrencyDisabledException(currency.name)

        val (balance, currencyDisabled) = transactionRpcService.balance(
            BalanceRequest(account.accountId, currency.name, ignoreDisabled)
        )
        if (currencyDisabled) throw CurrencyDisabledException(currency.name)

        return balance
    }

    /**
     * Credits [amount] of [currency] to the default account of [playerUuid] at most once per
     * external [reference] (e.g. a web shop transaction id).
     *
     * Works for offline players because the account is resolved by UUID. A repeated call with the
     * same reference returns [ExternalDepositResult.AlreadyCredited] and changes nothing; the
     * microservice enforces this with the unique transaction identifier, so it also holds across
     * several microservice instances. Disabled currencies are credited anyway because the external
     * payment has already been received.
     */
    suspend fun depositExternal(
        playerUuid: UUID,
        currency: Currency,
        amount: BigDecimal,
        reference: String
    ): ExternalDepositResult {
        val normalizedReference = ExternalDeposits.normalizeReference(reference)
            ?: return ExternalDepositResult.InvalidRequest(
                SerializableError(
                    "INVALID_EXTERNAL_REFERENCE",
                    "The external reference must be 1-${ExternalDeposits.MAX_REFERENCE_LENGTH} " +
                            "characters without whitespace"
                )
            )
        invalidAmount(amount, currency)?.let { return ExternalDepositResult.InvalidRequest(it) }

        val account = ClientAccountService.getDefaultAccount(playerUuid)
        val result = transactionRpcService.externalDeposit(
            ExternalDepositRequest(
                accountId = account.accountId,
                currencyName = currency.name,
                amount = amount,
                reference = normalizedReference
            )
        )

        if (result is ExternalDepositResult.Credited) {
            BalanceCache.balancesChanged(listOf(result.transaction))
        }

        return result
    }

    suspend fun commit(identifier: UUID): TransactionCommitResult =
        transactionRpcService.commit(identifier).also { BalanceCache.balancesChanged(it.transactions) }

    suspend fun rollback(identifier: UUID): TransactionRollbackResult =
        transactionRpcService.rollback(identifier).also { BalanceCache.balancesChanged(it.transactions) }

    suspend fun find(identifier: UUID): Transaction? = transactionRpcService.find(identifier)

    private fun createTransaction(
        account: Account,
        initiator: UUID,
        amount: BigDecimal,
        currency: Currency,
        ignoreMinimum: Boolean,
        additionalData: Set<TransactionData>,
        ignoreDisabled: Boolean,
        identifier: UUID = UUID.randomUUID()
    ) = TransactionImpl(
        identifier = identifier,
        senderAccountId = null,
        initiator = initiator,
        receiverAccountId = account.accountId,
        amount = amount,
        currencyName = currency.name,
        ignoreMinimumAmount = ignoreMinimum,
        data = additionalData,
        ignoreDisabledCurrency = ignoreDisabled
    )

    // The sender transaction books from the receiver's point of view (sender/receiver ids swapped)
    // exactly as surf-transaction did; the microservice relies on this layout.
    private fun createTransferTransactions(
        initiator: UUID,
        sender: Account,
        amount: BigDecimal,
        currency: Currency,
        receiver: Account,
        ignoreSenderMinimum: Boolean,
        ignoreReceiverMinimum: Boolean,
        additionalSenderData: Set<TransactionData>,
        additionalReceiverData: Set<TransactionData>,
        ignoreDisabled: Boolean,
        identifier: UUID
    ): Pair<TransactionImpl, TransactionImpl> {
        val senderTransaction = TransactionImpl(
            initiator = initiator,
            identifier = identifier,
            senderAccountId = receiver.accountId,
            receiverAccountId = sender.accountId,
            amount = amount.negate(),
            currencyName = currency.name,
            ignoreMinimumAmount = ignoreSenderMinimum,
            data = additionalSenderData.toSet(),
            ignoreDisabledCurrency = ignoreDisabled
        )
        val receiverTransaction = TransactionImpl(
            initiator = initiator,
            identifier = TransferIdentifiers.receiverSide(identifier),
            senderAccountId = sender.accountId,
            receiverAccountId = receiver.accountId,
            amount = amount,
            currencyName = currency.name,
            ignoreMinimumAmount = ignoreReceiverMinimum,
            data = additionalReceiverData.toSet(),
            ignoreDisabledCurrency = ignoreDisabled
        )
        return senderTransaction to receiverTransaction
    }

    /**
     * Checks the local registry, which may lag behind the microservice; the microservice enforces
     * the disabled state authoritatively.
     */
    private fun isDisabled(currency: Currency): Boolean =
        ClientCurrencyService.getCurrencyByName(currency.name)?.enabled == false

    /**
     * Checks the local registry, which may lag behind the microservice; the microservice enforces
     * the transfer lock authoritatively.
     */
    private fun isTransferLocked(currency: Currency): Boolean =
        ClientCurrencyService.getCurrencyByName(currency.name)?.transferable == false

    /**
     * The error for an [amount] that cannot be booked in [currency] (see [TransactionAmounts]);
     * the microservice checks it again against the stored scale.
     */
    private fun invalidAmount(amount: BigDecimal, currency: Currency) =
        TransactionAmounts.errorOrNull(amount, currency.scale)

    private fun Duration.timeoutMillisOrNull(): Long? =
        takeIf { it.isFinite() && it.isPositive() }
            ?.inWholeMilliseconds
            ?.takeIf { it > 0 }

    /**
     * Sends a reservation; when its answer is lost (timeout, connection), the identifiers are
     * handed to the caller in a [PendingReservationTimeoutException] for reconciliation.
     */
    private suspend fun <T> pendingRpcRequest(
        transactionIdentifiers: Set<UUID>,
        request: suspend () -> T
    ): T = sendKeepingIdentifiers(transactionIdentifiers, request) {
        PendingReservationTimeoutException(transactionIdentifiers, it)
    }

    /**
     * Sends an immediate booking; when its answer is lost (timeout, connection), the identifiers
     * are handed to the caller in a [TransactionOutcomeUnknownException]: the request may still be
     * carried out, and repeating it with the same identifier is safe.
     */
    private suspend fun <T> immediateRpcRequest(
        transactionIdentifiers: Set<UUID>,
        request: suspend () -> T
    ): T = sendKeepingIdentifiers(transactionIdentifiers, request) {
        TransactionOutcomeUnknownException(transactionIdentifiers, it)
    }
}

/** Transactions whose accounts' balances changed through this result. */
private val TransactionResult.transactions: List<Transaction>
    get() = when (this) {
        is TransactionResult.Success -> listOf(transaction)
        is TransactionResult.TransferSuccess -> listOf(senderTransaction, receiverTransaction)
        else -> emptyList()
    }

/** Transactions whose accounts' available balances changed by reserving them. */
private val PendingTransactionResult.transactions: List<Transaction>
    get() = when (this) {
        is PendingTransactionResult.Created -> listOf(transaction)
        is PendingTransactionResult.TransferCreated -> listOf(senderTransaction, receiverTransaction)
        else -> emptyList()
    }

/** Transactions whose accounts' balances changed by committing or expiring them. */
private val TransactionCommitResult.transactions: List<Transaction>
    get() = when (this) {
        is TransactionCommitResult.Committed -> listOf(transaction)
        is TransactionCommitResult.Expired -> listOf(transaction)
        else -> emptyList()
    }

/** Transactions whose accounts' available balances changed by releasing their reservation. */
private val TransactionRollbackResult.transactions: List<Transaction>
    get() = when (this) {
        is TransactionRollbackResult.RolledBack -> listOf(transaction)
        is TransactionRollbackResult.Expired -> listOf(transaction)
        else -> emptyList()
    }
