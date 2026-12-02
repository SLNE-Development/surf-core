package dev.slne.surf.core.core.common.transaction.account

import dev.slne.surf.core.api.transaction.account.Account
import dev.slne.surf.core.api.transaction.account.AccountAccess
import dev.slne.surf.core.api.transaction.account.result.AccountCreationResult
import dev.slne.surf.core.api.transaction.account.result.AccountDeleteResult
import java.util.*

class AccountAccessImpl(override val userUuid: UUID) : AccountAccess {
    override suspend fun getDefaultAccount(): Account {
        return CoreAccountService.getDefaultAccount(userUuid)
    }

    override suspend fun getAllAccounts(): Set<Account> {
        return CoreAccountService.getAllAccountsByOwner(userUuid)
    }

    override suspend fun createAccount(name: String): AccountCreationResult {
        return CoreAccountService.createAccount(userUuid, name)
    }

    override suspend fun getAccountByName(accountName: String): Account? {
        return CoreAccountService.getAccountByName(accountName)
    }

    override suspend fun deleteAccount(account: Account): AccountDeleteResult {
        return CoreAccountService.deleteAccount(account)
    }
}
