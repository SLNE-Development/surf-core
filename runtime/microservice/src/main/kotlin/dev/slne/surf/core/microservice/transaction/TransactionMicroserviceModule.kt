package dev.slne.surf.core.microservice.transaction

import dev.slne.surf.api.core.util.runWithFixedDelay
import dev.slne.surf.core.core.common.transaction.rpc.AccountRpcService
import dev.slne.surf.core.core.common.transaction.rpc.CurrencyRpcService
import dev.slne.surf.core.core.common.transaction.rpc.TransactionRpcService
import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.core.microservice.MicroserviceModule
import dev.slne.surf.core.microservice.createSchemaWithTables
import dev.slne.surf.core.microservice.error.registerReportedRpcService
import dev.slne.surf.core.microservice.transaction.db.SchemaMigrations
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
    private var expirationJob: Job? = null

    override suspend fun createTables() {
        createSchemaWithTables(
            CoreSchemas.transaction,
            AccountTable,
            AccountMemberTable,
            CurrencyTable,
            TransactionTable,
            TransactionDataTable
        )
        SchemaMigrations.migrate()
    }

    override fun registerRpcServices(rabbit: ServerRabbitMQApi) {
        rabbit.registerReportedRpcService<TransactionRpcService>(TransactionRpcServiceImpl)
        rabbit.registerReportedRpcService<AccountRpcService>(AccountRpcServiceImpl)
        rabbit.registerReportedRpcService<CurrencyRpcService>(CurrencyRpcServiceImpl)
    }

    /**
     * Expires overdue pending reservations now and then every 90 seconds. Failures are reported
     * and never stop the microservice from starting.
     */
    override suspend fun start() {
        expirationScope.launch { TransactionRepository.expireTransactions() }
        expirationJob =
            expirationScope.runWithFixedDelay(90.seconds, taskName = "Transaction expiration") {
                TransactionRepository.expireTransactions()
            }
    }

    override suspend fun stop() {
        expirationJob?.cancelAndJoin()
        expirationJob = null
    }
}
