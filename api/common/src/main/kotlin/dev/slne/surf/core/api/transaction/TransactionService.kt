package dev.slne.surf.core.api.transaction

import dev.slne.surf.core.api.feature.requiredFeatureService
import dev.slne.surf.core.api.transaction.util.InternalTransactionApi
import java.util.UUID

@InternalTransactionApi
interface TransactionService {

    suspend fun commit(identifier: UUID): TransactionCommitResult

    suspend fun rollback(identifier: UUID): TransactionRollbackResult

    suspend fun find(identifier: UUID): Transaction?

    companion object : TransactionService by instance {
        val INSTANCE get() = instance
    }
}

@OptIn(InternalTransactionApi::class)
private val instance = requiredFeatureService<TransactionService>("transaction")
