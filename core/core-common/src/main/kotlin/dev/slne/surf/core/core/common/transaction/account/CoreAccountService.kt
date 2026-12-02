package dev.slne.surf.core.core.common.transaction.account

import dev.slne.surf.api.core.util.requiredService
import dev.slne.surf.core.api.transaction.account.Account
import dev.slne.surf.core.api.transaction.account.AccountService
import dev.slne.surf.core.api.transaction.account.member.results.AccountMemberResult
import dev.slne.surf.core.api.transaction.account.result.AccountDeleteResult
import java.util.*

interface CoreAccountService : AccountService {
    suspend fun getAllAccountsByOwner(ownerUuid: UUID): Set<Account>
    suspend fun getDefaultAccount(playerUuid: UUID): Account

    suspend fun deleteAccount(account: Account): AccountDeleteResult

    suspend fun addMemberToAccount(
        accountId: UUID,
        executor: UUID,
        target: UUID
    ): AccountMemberResult

    suspend fun removeMemberFromAccount(
        accountId: UUID,
        executor: UUID,
        target: UUID
    ): AccountMemberResult

    suspend fun completeAccountNameSuggestions(input: String, maxSuggestions: Int): List<String>

    /** The client implementation, unguarded (see `CoreTransactionService`). */
    companion object : CoreAccountService by requiredService<AccountService>() as CoreAccountService
}
