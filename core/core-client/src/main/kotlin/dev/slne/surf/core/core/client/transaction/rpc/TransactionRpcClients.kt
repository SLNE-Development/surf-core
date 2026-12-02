package dev.slne.surf.core.core.client.transaction.rpc

import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.common.transaction.rpc.AccountRpcService
import dev.slne.surf.core.core.common.transaction.rpc.CurrencyRpcService
import dev.slne.surf.core.core.common.transaction.rpc.TransactionRpcService
import dev.slne.surf.monitoring.metrics.timed

val transactionRpcService by lazy { SurfCoreClient.rabbitApi.createRpcService<TransactionRpcService>().timed() }
val accountRpcService by lazy { SurfCoreClient.rabbitApi.createRpcService<AccountRpcService>().timed() }
val currencyRpcService by lazy { SurfCoreClient.rabbitApi.createRpcService<CurrencyRpcService>().timed() }
