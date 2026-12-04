package dev.slne.surf.core.core.client.transaction.balance

import com.github.benmanes.caffeine.cache.AsyncLoadingCache
import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.github.benmanes.caffeine.cache.AsyncCacheLoader
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.transaction.Transaction
import dev.slne.surf.core.api.transaction.TransactionState
import dev.slne.surf.core.api.transaction.currency.Currency
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.transaction.account.ClientAccountService
import dev.slne.surf.core.core.client.transaction.currency.ClientCurrencyService
import dev.slne.surf.core.core.client.transaction.redis.events.balance.BalanceChangedEvent
import dev.slne.surf.core.core.client.transaction.rpc.transactionRpcService
import dev.slne.surf.core.core.common.transaction.rpc.BalanceRequest
import dev.slne.surf.monitoring.error.SurfErrorReporter
import java.math.BigDecimal
import java.util.*
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executor
import java.time.Duration
import java.time.Instant
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toKotlinDuration
import kotlin.time.toJavaDuration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.future.future
import kotlinx.coroutines.launch

/**
 * Locally cached balances of default accounts, readable without suspending.
 *
 * Cached balances are never recalculated locally: whenever a transaction touches an account,
 * the balance is queried from the microservice again (see [balancesChanged]). Because a lost
 * [BalanceChangedEvent] or a reservation that expires changes a balance without anyone telling
 * this server, a balance that was last queried more than [MAX_AGE] ago is also queried again when
 * it is read (the stale value is returned meanwhile), and the accounts of a reservation made here
 * are queried again when it expires.
 */
object BalanceCache {
    private val log = logger()
    private val expireAfterAccess = 10.minutes.toJavaDuration()
    private val MISSING_ACCOUNT_RECHECK = 30.seconds

    /** How old a cached balance may get before reading it queries it again. */
    val MAX_AGE = 30.seconds

    private val scope = CoroutineScope(
        Dispatchers.IO + SupervisorJob() + CoroutineName("surf-core-transaction-balances") +
                SurfErrorReporter.coroutineHandler("transaction")
    )

    /**
     * The default account id per player; empty while the player has none. Looked up without
     * creating an account, so placeholders for arbitrary players (NPCs, typos) leave nothing
     * behind. A missing account is looked up again in the background every
     * [MISSING_ACCOUNT_RECHECK] while it is read (zero is served meanwhile); a found id never
     * changes and is kept as long as it is read.
     */
    private val defaultAccountIds: AsyncLoadingCache<UUID, Optional<UUID>> = Caffeine.newBuilder()
        .expireAfterAccess(expireAfterAccess)
        .refreshAfterWrite(MISSING_ACCOUNT_RECHECK.toJavaDuration())
        .buildAsync(object : AsyncCacheLoader<UUID, Optional<UUID>> {
            override fun asyncLoad(playerUuid: UUID, executor: Executor): CompletableFuture<Optional<UUID>> =
                scope.future { Optional.ofNullable(ClientAccountService.findDefaultAccount(playerUuid)?.accountId) }

            override fun asyncReload(
                playerUuid: UUID,
                oldValue: Optional<UUID>,
                executor: Executor
            ): CompletableFuture<Optional<UUID>> =
                if (needsAccountRecheck(oldValue)) asyncLoad(playerUuid, executor)
                else CompletableFuture.completedFuture(oldValue)
        })

    /** Whether a refresh of a looked-up default account id has to ask the microservice again. */
    internal fun needsAccountRecheck(accountId: Optional<UUID>): Boolean = accountId.isEmpty

    private val balances: Cache<BalanceKey, CachedBalance> = Caffeine.newBuilder()
        .expireAfterAccess(expireAfterAccess)
        .build()

    /**
     * Returns the cached balance of the default account of [playerUuid] in [currency].
     *
     * Returns `null` while the balance is not cached yet and starts loading it in the background,
     * and while [currency] is disabled unless [ignoreDisabled] is set. A player without an account
     * has a balance of zero. Entries of a disabled
     * currency are kept and refreshed, so they are available again as soon as it is re-enabled.
     */
    fun cachedBalance(
        playerUuid: UUID,
        currency: Currency,
        ignoreDisabled: Boolean = false
    ): BigDecimal? {
        val disabled = ClientCurrencyService.getCurrencyByName(currency.name)?.enabled == false
        if (disabled && !ignoreDisabled) return null
        val accountId = defaultAccountIds.get(playerUuid).getNowOrNull() ?: return null
        if (accountId.isEmpty) return BigDecimal.ZERO
        val key = BalanceKey(accountId.get(), currency.name)

        val entry = balances.get(key) { CachedBalance().also { refresh(key, it) } }
        if (entry.isStale(System.nanoTime(), MAX_AGE)) refresh(key, entry)
        return entry.value
    }

    /**
     * Re-queries the cached balances touched by [transactions] on this server and notifies all
     * other servers to do the same.
     */
    fun balancesChanged(transactions: Collection<Transaction>) {
        if (transactions.isEmpty()) return

        transactions.groupBy { it.currency.name }.forEach { (currencyName, changed) ->
            val accountIds = changed
                .flatMap { listOfNotNull(it.senderAccountId, it.receiverAccountId) }
                .toSet()

            refreshAccounts(accountIds, currencyName)
            refreshWhenReservationsExpire(changed, accountIds, currencyName)

            scope.launch {
                SurfCoreClient.redisApi.publishEvent(BalanceChangedEvent(accountIds, currencyName)).await()
            }
        }
    }

    /**
     * Re-queries the balances of [accountIds] in [currencyName] that are cached on this server.
     */
    fun refreshAccounts(accountIds: Collection<UUID>, currencyName: String) {
        for (accountId in accountIds) {
            val key = BalanceKey(accountId, currencyName)
            val entry = balances.policy().getIfPresentQuietly(key) ?: continue

            refresh(key, entry)
        }
    }

    /**
     * A reservation that is neither committed nor rolled back releases its amount when it expires,
     * which nobody announces; query the balances again shortly after that.
     */
    private fun refreshWhenReservationsExpire(
        transactions: List<Transaction>,
        accountIds: Set<UUID>,
        currencyName: String
    ) {
        val expiresAt = transactions
            .filter { it.state == TransactionState.PENDING }
            .mapNotNull { it.expiresAt }
            .maxOrNull() ?: return

        scope.launch {
            delay(Duration.between(Instant.now(), expiresAt).toKotlinDuration() + 1.seconds)
            refreshAccounts(accountIds, currencyName)
        }
    }

    fun disposeScope() {
        scope.cancel("Disposing BalanceCache scope")
    }

    private fun refresh(key: BalanceKey, entry: CachedBalance) {
        val version = entry.nextVersion(System.nanoTime())

        scope.launch {
            try {
                val (balance) = transactionRpcService.balance(
                    BalanceRequest(key.accountId, key.currencyName, ignoreDisabled = true)
                )

                entry.update(version, balance)
            } catch (cause: CancellationException) {
                throw cause
            } catch (cause: Throwable) {
                log.atWarning()
                    .withCause(cause)
                    .log("Failed to refresh balance of account ${key.accountId} in ${key.currencyName}")

                // Never loaded: drop the entry so the next access retries instead of staying empty.
                if (entry.value == null) {
                    balances.asMap().remove(key, entry)
                }
            }
        }
    }

    private fun <T : Any> CompletableFuture<T>.getNowOrNull(): T? =
        if (isDone && !isCompletedExceptionally) join() else null

    private data class BalanceKey(val accountId: UUID, val currencyName: String)

    internal class CachedBalance {
        @Volatile
        var value: BigDecimal? = null
            private set

        private var requestedVersion = 0L
        private var appliedVersion = 0L

        /** [System.nanoTime] of the last query; a failed query also counts, to avoid a retry storm. */
        @Volatile
        private var requestedAt = 0L

        @Synchronized
        fun nextVersion(now: Long): Long {
            requestedAt = now
            return ++requestedVersion
        }

        /** Whether the last query started at least [maxAge] before [now]. */
        fun isStale(now: Long, maxAge: kotlin.time.Duration): Boolean =
            now - requestedAt >= maxAge.inWholeNanoseconds

        /** Applies [balance] unless a refresh that started later has already been applied. */
        @Synchronized
        fun update(version: Long, balance: BigDecimal) {
            if (version < appliedVersion) return

            appliedVersion = version
            value = balance
        }
    }
}
