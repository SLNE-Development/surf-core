package dev.slne.surf.core.core.common.transaction

import dev.slne.surf.api.core.util.requiredService
import dev.slne.surf.core.api.transaction.SurfTransactionApi
import dev.slne.surf.core.api.transaction.account.member.results.AccountMemberResult
import dev.slne.surf.core.core.common.transaction.account.AccountImpl
import java.util.*

/**
 * The operations the transaction domain objects ([AccountImpl], [TransactionImpl]) need from the
 * [SurfTransactionApi] implementation of the client.
 */
interface CoreTransactionApi : SurfTransactionApi {

    suspend fun addAccountMember(accountId: UUID, executor: UUID, target: UUID): AccountMemberResult

    suspend fun removeAccountMember(accountId: UUID, executor: UUID, target: UUID): AccountMemberResult

    /**
     * The client implementation, unguarded: [SurfTransactionApi.INSTANCE] is a feature-guard proxy
     * that cannot be cast to this interface. The implementation is a stateless delegate, so a
     * second instance from the service loader is fine.
     */
    companion object :
        CoreTransactionApi by (
            requiredService<SurfTransactionApi>() as? CoreTransactionApi
                ?: error("The SurfTransactionApi service is not the surf-core client implementation (CoreTransactionApi)")
        )
}
