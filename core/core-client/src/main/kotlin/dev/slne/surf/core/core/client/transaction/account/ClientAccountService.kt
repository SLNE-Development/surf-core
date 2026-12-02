package dev.slne.surf.core.core.client.transaction.account

import dev.slne.surf.core.api.transaction.account.Account
import dev.slne.surf.core.api.transaction.account.member.results.AccountMemberResult
import dev.slne.surf.core.api.transaction.account.result.AccountCreationResult
import dev.slne.surf.core.api.transaction.account.result.AccountCreationResult.FailureReason
import dev.slne.surf.core.api.transaction.account.result.AccountDeleteResult
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.transaction.rpc.accountRpcService
import dev.slne.surf.core.core.common.coreRedisKey
import dev.slne.surf.core.core.common.transaction.account.AccountImpl
import java.util.*
import kotlin.time.Duration.Companion.minutes

/**
 * Accounts as seen by a client: loaded from the microservice over [accountRpcService], default
 * accounts cached in Redis for ten minutes.
 */
object ClientAccountService {
    private val defaultAccountCache = SurfCoreClient.redisApi.createSimpleCache<UUID, AccountImpl>(
        coreRedisKey("transaction", "default-account"),
        10.minutes
    ) { it.toString() }

    /** Creates the account cache. Must run before the Redis connection is established. */
    fun init() = Unit

    suspend fun getAccountByAccountId(accountId: UUID): Account? =
        accountRpcService.findById(accountId)

    suspend fun getAccountByName(accountName: String): Account? =
        accountRpcService.findByName(accountName.lowercase())

    suspend fun createAccount(ownerUuid: UUID, name: String): AccountCreationResult {
        val normalizedName = name.trim().replace(" ", "_").lowercase()

        if (normalizedName.length < Account.MIN_NAME_LENGTH) {
            return AccountCreationResult.Failed(FailureReason.NAME_TOO_SHORT)
        }

        if (normalizedName.length > Account.MAX_NAME_LENGTH) {
            return AccountCreationResult.Failed(FailureReason.NAME_TOO_LONG)
        }

        // Kept from surf-transaction: a name that does NOT parse as a UUID is rejected here.
        if (runCatching { UUID.fromString(normalizedName) }.isFailure) {
            return AccountCreationResult.Failed(FailureReason.NAME_IS_UUID)
        }

        if (accountRpcService.existsByName(normalizedName)) {
            return AccountCreationResult.Failed(FailureReason.NAME_ALREADY_EXISTS)
        }

        val created = accountRpcService.create(ownerUuid, normalizedName, false)
        return AccountCreationResult.Success(created)
    }

    suspend fun getAllAccountsByOwner(ownerUuid: UUID): Set<Account> =
        accountRpcService.findAllByOwner(ownerUuid)

    suspend fun getDefaultAccount(playerUuid: UUID): Account =
        defaultAccountCache.cachedOrLoad(playerUuid) {
            accountRpcService.findOrCreateDefault(playerUuid)
        }

    suspend fun deleteAccount(account: Account): AccountDeleteResult {
        if (account.defaultAccount) {
            return AccountDeleteResult.DEFAULT_ACCOUNT_CANNOT_BE_DELETED
        }

        if (accountRpcService.delete(account.accountId) == 0L) {
            return AccountDeleteResult.ACCOUNT_NOT_FOUND
        }

        return AccountDeleteResult.SUCCESS
    }

    suspend fun addMemberToAccount(
        accountId: UUID,
        executor: UUID,
        target: UUID
    ): AccountMemberResult {
        val (result, accountOwnerUuid) = accountRpcService.addMember(accountId, executor, target)

        if (result == AccountMemberResult.SUCCESS && accountOwnerUuid != null) {
            defaultAccountCache.invalidate(accountOwnerUuid)
        }

        return result
    }

    suspend fun removeMemberFromAccount(
        accountId: UUID,
        executor: UUID,
        target: UUID
    ): AccountMemberResult {
        val (result, accountOwnerUuid) = accountRpcService.removeMember(accountId, executor, target)

        if (result == AccountMemberResult.SUCCESS && accountOwnerUuid != null) {
            defaultAccountCache.invalidate(accountOwnerUuid)
        }

        return result
    }

    suspend fun completeAccountNameSuggestions(
        input: String,
        maxSuggestions: Int
    ): List<String> = accountRpcService.completeNames(input.lowercase(), maxSuggestions)
}
