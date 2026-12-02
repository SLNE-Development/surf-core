package dev.slne.surf.core.api.transaction.user

import dev.slne.surf.core.api.feature.requiredFeatureService
import dev.slne.surf.core.api.transaction.util.InternalTransactionApi
import java.util.*

/**
 * Internal service for resolving [TransactionUser] instances.
 *
 * This service is used by the transaction feature to obtain a user-scoped API
 * entry point for transaction and account operations.
 *
 * This API is strictly internal to the transaction feature and must not be
 * used by external consumers.
 */
@InternalTransactionApi
interface TransactionUserService {

    /**
     * Resolves the [TransactionUser] for the given [uuid].
     *
     * Implementations may create the user instance lazily and/or cache it.
     *
     * @param uuid the UUID of the user
     * @return the resolved [TransactionUser]
     */
    fun byUuid(uuid: UUID): TransactionUser

    companion object : TransactionUserService by instance {
        val INSTANCE get() = instance
    }
}

@OptIn(InternalTransactionApi::class)
private val instance = requiredFeatureService<TransactionUserService>("transaction")
