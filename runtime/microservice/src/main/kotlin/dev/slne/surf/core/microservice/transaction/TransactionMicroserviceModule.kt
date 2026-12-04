package dev.slne.surf.core.microservice.transaction

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.api.core.util.runWithFixedDelay
import dev.slne.surf.core.core.common.transaction.rpc.AccountRpcService
import dev.slne.surf.core.core.common.transaction.rpc.CurrencyRpcService
import dev.slne.surf.core.core.common.transaction.rpc.TransactionRpcService
import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.core.microservice.MicroserviceModule
import dev.slne.surf.core.microservice.createSchemaWithTables
import dev.slne.surf.core.microservice.error.registerReportedRpcService
import dev.slne.surf.core.microservice.transaction.db.account.AccountMemberTable
import dev.slne.surf.core.microservice.transaction.db.account.AccountTable
import dev.slne.surf.core.microservice.transaction.db.currency.CurrencyTable
import dev.slne.surf.core.microservice.transaction.db.transaction.TransactionRepository
import dev.slne.surf.core.microservice.transaction.db.transaction.table.TransactionDataTable
import dev.slne.surf.core.microservice.transaction.db.transaction.table.TransactionTable
import dev.slne.surf.core.microservice.transaction.rpc.AccountRpcServiceImpl
import dev.slne.surf.core.microservice.transaction.rpc.CurrencyRpcServiceImpl
import dev.slne.surf.core.microservice.transaction.rpc.TransactionRpcServiceImpl
import dev.slne.surf.monitoring.error.SurfErrorReporter
import dev.slne.surf.rabbitmq.api.ServerRabbitMQApi
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch

/**
 * Accounts, currencies and transactions (formerly the surf-transaction microservice), stored in
 * the [CoreSchemas.transaction] schema.
 */
object TransactionMicroserviceModule : MicroserviceModule {
    private val expirationScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default + CoroutineName("surf-core-transaction-expiration") +
                SurfErrorReporter.coroutineHandler("transaction")
    )
    private val log = logger()
    private var expirationJobs: List<Job> = emptyList()

    override suspend fun createTables() {
        createSchemaWithTables(
            CoreSchemas.transaction,
            AccountTable,
            AccountMemberTable,
            CurrencyTable,
            TransactionTable,
            TransactionDataTable
        )
    }

    override fun registerRpcServices(rabbit: ServerRabbitMQApi) {
        rabbit.registerReportedRpcService<TransactionRpcService>(TransactionRpcServiceImpl)
        rabbit.registerReportedRpcService<AccountRpcService>(AccountRpcServiceImpl)
        rabbit.registerReportedRpcService<CurrencyRpcService>(CurrencyRpcServiceImpl)
    }

    /**
     * Expires overdue pending reservations now and then every 90 seconds. Failures are logged and
     * reported (the next run tries again) and never stop the microservice from starting.
     */
    override suspend fun start() {
        expirationJobs = listOf(
            expirationScope.launch { expireDue() },
            expirationScope.runWithFixedDelay(90.seconds, taskName = "Transaction expiration") {
                expireDue()
            }
        )
    }

    private suspend fun expireDue() {
        try {
            val expired = TransactionRepository.expireTransactions()
            if (expired > 0) log.atInfo().log("Expired %d pending transactions", expired)
        } catch (cause: CancellationException) {
            throw cause
        } catch (cause: Exception) {
            // ERROR with a throwable: the log appender reports it (docs/error-reporting.md).
            log.atSevere().withCause(cause).log("Could not expire the overdue pending transactions")
        }
    }

    override suspend fun stop() {
        expirationJobs.forEach { it.cancelAndJoin() }
        expirationJobs = emptyList()
    }
}
