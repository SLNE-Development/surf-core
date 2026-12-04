package dev.slne.surf.core.core.client.transaction.api

import com.google.auto.service.AutoService
import dev.slne.surf.core.api.transaction.PendingTransactionResult
import dev.slne.surf.core.api.transaction.SurfTransactionApi
import dev.slne.surf.core.api.transaction.Transaction
import dev.slne.surf.core.api.transaction.TransactionCommitResult
import dev.slne.surf.core.api.transaction.TransactionResult
import dev.slne.surf.core.api.transaction.TransactionRollbackResult
import dev.slne.surf.core.api.transaction.account.Account
import dev.slne.surf.core.api.transaction.account.member.results.AccountMemberResult
import dev.slne.surf.core.api.transaction.account.result.AccountCreationResult
import dev.slne.surf.core.api.transaction.account.result.AccountDeleteResult
import dev.slne.surf.core.api.transaction.currency.Currency
import dev.slne.surf.core.api.transaction.data.TransactionData
import dev.slne.surf.core.api.transaction.transactional.PendingExecutionDecision
import dev.slne.surf.core.api.transaction.transactional.PendingExecutionResult
import dev.slne.surf.core.api.transaction.transactional.PendingRollbackPolicy
import dev.slne.surf.core.core.client.transaction.ClientTransactionService
import dev.slne.surf.core.core.client.transaction.account.ClientAccountService
import dev.slne.surf.core.core.client.transaction.balance.BalanceCache
import dev.slne.surf.core.core.client.transaction.currency.ClientCurrencyService
import dev.slne.surf.core.core.common.transaction.CoreTransactionApi
import dev.slne.surf.core.core.common.transaction.transactional.executePendingReservation
import dev.slne.surf.core.core.common.transaction.transactional.executePendingReservationDecision
import java.math.BigDecimal
import java.util.*
import kotlin.time.Duration

/**
 * [SurfTransactionApi] of the clients: currencies from [ClientCurrencyService], accounts from
 * [ClientAccountService], bookings through [ClientTransactionService], cached balances from
 * [BalanceCache]. Stateless, so the guarded API instance and the unguarded [CoreTransactionApi]
 * companion may be two instances.
 */
@AutoService(SurfTransactionApi::class)
class SurfTransactionApiImpl : CoreTransactionApi {

    // ---------------------------------------------------------------- currencies

    override val defaultCurrency: Currency get() = ClientCurrencyService.defaultCurrency
    override val currencies: Set<Currency> get() = ClientCurrencyService.currencies
    override val enabledCurrencies: Set<Currency>
        get() = ClientCurrencyService.currencies.filterTo(mutableSetOf()) { it.enabled }

    override fun findCurrency(name: String): Currency? = ClientCurrencyService.getCurrencyByName(name)

    // ---------------------------------------------------------------- accounts

    override suspend fun findAccount(accountId: UUID): Account? =
        ClientAccountService.getAccountByAccountId(accountId)

    override suspend fun findAccountByName(name: String): Account? =
        ClientAccountService.getAccountByName(name)

    override suspend fun defaultAccount(uuid: UUID): Account =
        ClientAccountService.getDefaultAccount(uuid)

    override suspend fun findAccountsByOwner(owner: UUID): Set<Account> =
        ClientAccountService.getAllAccountsByOwner(owner)

    override suspend fun createAccount(owner: UUID, name: String): AccountCreationResult =
        ClientAccountService.createAccount(owner, name)

    override suspend fun deleteAccount(account: Account): AccountDeleteResult =
        ClientAccountService.deleteAccount(account)

    override suspend fun addAccountMember(
        accountId: UUID,
        executor: UUID,
        target: UUID
    ): AccountMemberResult = ClientAccountService.addMemberToAccount(accountId, executor, target)

    override suspend fun removeAccountMember(
        accountId: UUID,
        executor: UUID,
        target: UUID
    ): AccountMemberResult = ClientAccountService.removeMemberFromAccount(accountId, executor, target)

    // ---------------------------------------------------------------- balances

    override suspend fun balance(
        account: Account,
        currency: Currency,
        ignoreDisabled: Boolean
    ): BigDecimal = ClientTransactionService.balance(account, currency, ignoreDisabled)

    override fun cachedBalance(uuid: UUID, currency: Currency, ignoreDisabled: Boolean): BigDecimal? =
        BalanceCache.cachedBalance(uuid, currency, ignoreDisabled)

    // ---------------------------------------------------------------- immediate transactions

    override suspend fun deposit(
        account: Account,
        initiator: UUID,
        amount: BigDecimal,
        currency: Currency,
        ignoreMinimum: Boolean,
        vararg additionalData: TransactionData,
        ignoreDisabled: Boolean,
        identifier: UUID
    ): TransactionResult = ClientTransactionService.deposit(
        account,
        initiator,
        amount,
        currency,
        ignoreMinimum,
        *additionalData,
        ignoreDisabled = ignoreDisabled,
        identifier = identifier
    )

    override suspend fun withdraw(
        account: Account,
        initiator: UUID,
        amount: BigDecimal,
        currency: Currency,
        ignoreMinimum: Boolean,
        vararg additionalData: TransactionData,
        ignoreDisabled: Boolean,
        identifier: UUID
    ): TransactionResult = ClientTransactionService.withdraw(
        account,
        initiator,
        amount,
        currency,
        ignoreMinimum,
        *additionalData,
        ignoreDisabled = ignoreDisabled,
        identifier = identifier
    )

    override suspend fun transfer(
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
    ): TransactionResult = ClientTransactionService.transfer(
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

    // ---------------------------------------------------------------- pending reservations

    override suspend fun beginDeposit(
        account: Account,
        initiator: UUID,
        amount: BigDecimal,
        currency: Currency,
        timeout: Duration,
        ignoreMinimum: Boolean,
        vararg additionalData: TransactionData,
        ignoreDisabled: Boolean
    ): PendingTransactionResult = ClientTransactionService.beginDeposit(
        account,
        initiator,
        amount,
        currency,
        timeout,
        ignoreMinimum,
        *additionalData,
        ignoreDisabled = ignoreDisabled
    )

    override suspend fun beginWithdrawal(
        account: Account,
        initiator: UUID,
        amount: BigDecimal,
        currency: Currency,
        timeout: Duration,
        ignoreMinimum: Boolean,
        vararg additionalData: TransactionData,
        ignoreDisabled: Boolean
    ): PendingTransactionResult = ClientTransactionService.beginWithdrawal(
        account,
        initiator,
        amount,
        currency,
        timeout,
        ignoreMinimum,
        *additionalData,
        ignoreDisabled = ignoreDisabled
    )

    override suspend fun beginTransfer(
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
    ): PendingTransactionResult = ClientTransactionService.beginTransfer(
        initiator,
        sender,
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

    override suspend fun <T> withPendingDeposit(
        account: Account,
        initiator: UUID,
        amount: BigDecimal,
        currency: Currency,
        timeout: Duration,
        ignoreMinimum: Boolean,
        additionalData: Set<TransactionData>,
        rollbackOn: PendingRollbackPolicy,
        ignoreDisabled: Boolean,
        block: suspend (UUID) -> T
    ): PendingExecutionResult<T> = executePendingReservation(
        reservation = beginDeposit(
            account,
            initiator,
            amount,
            currency,
            timeout,
            ignoreMinimum,
            *additionalData.toTypedArray(),
            ignoreDisabled = ignoreDisabled
        ),
        rollbackOn = rollbackOn,
        block = block,
        commit = Transaction::commit,
        rollback = Transaction::rollback
    )

    override suspend fun <T> withPendingWithdrawal(
        account: Account,
        initiator: UUID,
        amount: BigDecimal,
        currency: Currency,
        timeout: Duration,
        ignoreMinimum: Boolean,
        additionalData: Set<TransactionData>,
        rollbackOn: PendingRollbackPolicy,
        ignoreDisabled: Boolean,
        block: suspend (UUID) -> T
    ): PendingExecutionResult<T> = executePendingReservation(
        reservation = beginWithdrawal(
            account,
            initiator,
            amount,
            currency,
            timeout,
            ignoreMinimum,
            *additionalData.toTypedArray(),
            ignoreDisabled = ignoreDisabled
        ),
        rollbackOn = rollbackOn,
        block = block,
        commit = Transaction::commit,
        rollback = Transaction::rollback
    )

    override suspend fun <T> withPendingTransfer(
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
        rollbackOn: PendingRollbackPolicy,
        ignoreDisabled: Boolean,
        block: suspend (UUID) -> T
    ): PendingExecutionResult<T> = executePendingReservation(
        reservation = beginTransfer(
            initiator,
            sender,
            amount,
            currency,
            receiver,
            timeout,
            ignoreSenderMinimum,
            ignoreReceiverMinimum,
            additionalSenderData,
            additionalReceiverData,
            ignoreDisabled
        ),
        rollbackOn = rollbackOn,
        block = block,
        commit = Transaction::commit,
        rollback = Transaction::rollback
    )

    override suspend fun <T> withPendingDepositDecision(
        account: Account,
        initiator: UUID,
        amount: BigDecimal,
        currency: Currency,
        timeout: Duration,
        ignoreMinimum: Boolean,
        additionalData: Set<TransactionData>,
        rollbackOn: PendingRollbackPolicy,
        ignoreDisabled: Boolean,
        block: suspend (UUID) -> PendingExecutionDecision<T>
    ): PendingExecutionResult<T> = executePendingReservationDecision(
        reservation = beginDeposit(
            account,
            initiator,
            amount,
            currency,
            timeout,
            ignoreMinimum,
            *additionalData.toTypedArray(),
            ignoreDisabled = ignoreDisabled
        ),
        rollbackOn = rollbackOn,
        block = block,
        commit = Transaction::commit,
        rollback = Transaction::rollback
    )

    override suspend fun <T> withPendingWithdrawalDecision(
        account: Account,
        initiator: UUID,
        amount: BigDecimal,
        currency: Currency,
        timeout: Duration,
        ignoreMinimum: Boolean,
        additionalData: Set<TransactionData>,
        rollbackOn: PendingRollbackPolicy,
        ignoreDisabled: Boolean,
        block: suspend (UUID) -> PendingExecutionDecision<T>
    ): PendingExecutionResult<T> = executePendingReservationDecision(
        reservation = beginWithdrawal(
            account,
            initiator,
            amount,
            currency,
            timeout,
            ignoreMinimum,
            *additionalData.toTypedArray(),
            ignoreDisabled = ignoreDisabled
        ),
        rollbackOn = rollbackOn,
        block = block,
        commit = Transaction::commit,
        rollback = Transaction::rollback
    )

    override suspend fun <T> withPendingTransferDecision(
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
        rollbackOn: PendingRollbackPolicy,
        ignoreDisabled: Boolean,
        block: suspend (UUID) -> PendingExecutionDecision<T>
    ): PendingExecutionResult<T> = executePendingReservationDecision(
        reservation = beginTransfer(
            initiator,
            sender,
            amount,
            currency,
            receiver,
            timeout,
            ignoreSenderMinimum,
            ignoreReceiverMinimum,
            additionalSenderData,
            additionalReceiverData,
            ignoreDisabled
        ),
        rollbackOn = rollbackOn,
        block = block,
        commit = Transaction::commit,
        rollback = Transaction::rollback
    )

    // ---------------------------------------------------------------- transactions

    override suspend fun findTransaction(identifier: UUID): Transaction? =
        ClientTransactionService.find(identifier)

    override suspend fun commitTransaction(identifier: UUID): TransactionCommitResult =
        ClientTransactionService.commit(identifier)

    override suspend fun rollbackTransaction(identifier: UUID): TransactionRollbackResult =
        ClientTransactionService.rollback(identifier)
}
