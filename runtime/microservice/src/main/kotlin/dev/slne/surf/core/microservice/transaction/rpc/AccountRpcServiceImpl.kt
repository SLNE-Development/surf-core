package dev.slne.surf.core.microservice.transaction.rpc

import dev.slne.surf.core.api.transaction.account.result.AccountDeleteResult
import dev.slne.surf.core.core.common.transaction.account.AccountImpl
import dev.slne.surf.core.core.common.transaction.rpc.AccountMemberChange
import dev.slne.surf.core.core.common.transaction.rpc.AccountRpcService
import dev.slne.surf.core.microservice.transaction.db.account.AccountRepository
import java.util.*

object AccountRpcServiceImpl : AccountRpcService {
    override suspend fun findById(accountId: UUID): AccountImpl? =
        AccountRepository.findAccountByAccountId(accountId)

    override suspend fun findByName(name: String): AccountImpl? =
        AccountRepository.findAccountByName(name)

    override suspend fun existsByName(name: String): Boolean =
        AccountRepository.existsByAccountName(name)

    override suspend fun findAllByOwner(ownerId: UUID): Set<AccountImpl> =
        AccountRepository.findAccountsByOwner(ownerId)

    override suspend fun create(ownerId: UUID, name: String, defaultAccount: Boolean): AccountImpl =
        AccountRepository.createAccount(
            ownerId = ownerId,
            name = name,
            defaultAccount = defaultAccount
        )

    override suspend fun findOrCreateDefault(playerUuid: UUID): AccountImpl =
        AccountRepository.findOrCreateDefaultAccount(playerUuid)

    override suspend fun delete(accountId: UUID): AccountDeleteResult =
        AccountRepository.deleteAccount(accountId)

    override suspend fun addMember(accountId: UUID, executor: UUID, target: UUID): AccountMemberChange {
        val (result, accountOwnerUuid) = AccountRepository.addMemberToAccount(
            accountId = accountId,
            executor = executor,
            target = target
        )
        return AccountMemberChange(result, accountOwnerUuid)
    }

    override suspend fun removeMember(accountId: UUID, executor: UUID, target: UUID): AccountMemberChange {
        val (result, accountOwnerUuid) = AccountRepository.removeMemberFromAccount(
            accountId = accountId,
            executor = executor,
            target = target
        )
        return AccountMemberChange(result, accountOwnerUuid)
    }

    override suspend fun completeNames(input: String, maxSuggestions: Int): List<String> =
        AccountRepository.completeAccountNameSuggestions(input, maxSuggestions)
}
