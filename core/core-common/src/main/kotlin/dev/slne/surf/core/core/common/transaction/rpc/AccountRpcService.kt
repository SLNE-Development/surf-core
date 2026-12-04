package dev.slne.surf.core.core.common.transaction.rpc

import dev.slne.surf.core.api.transaction.account.member.results.AccountMemberResult
import dev.slne.surf.core.api.transaction.account.result.AccountDeleteResult
import dev.slne.surf.core.core.common.transaction.account.AccountImpl
import dev.slne.surf.rabbitmq.api.rpc.RpcService
import java.util.*
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable

/**
 * Accounts of the transaction feature, stored by the microservice. Replaces the former
 * surf-transaction account request packets one to one.
 */
@RpcService
interface AccountRpcService {
    suspend fun findById(accountId: UUID): AccountImpl?

    /** [name] is compared as given; clients lower-case it. */
    suspend fun findByName(name: String): AccountImpl?

    suspend fun existsByName(name: String): Boolean

    suspend fun findAllByOwner(ownerId: UUID): Set<AccountImpl>

    /** The created account, or `null` when [name] is taken. */
    suspend fun create(ownerId: UUID, name: String, defaultAccount: Boolean): AccountImpl?

    /** The default account of [playerUuid], created on first use. */
    suspend fun findOrCreateDefault(playerUuid: UUID): AccountImpl

    /** The default account of [playerUuid], or `null` while they have none; creates nothing. */
    suspend fun findDefault(playerUuid: UUID): AccountImpl?

    /**
     * Deletes the account unless it is a default account or transactions were booked on it; the
     * microservice checks both.
     */
    suspend fun delete(accountId: UUID): AccountDeleteResult

    /** Only the owner ([executor]) may change the members; the microservice checks it. */
    suspend fun addMember(accountId: UUID, executor: UUID, target: UUID): AccountMemberChange

    suspend fun removeMember(accountId: UUID, executor: UUID, target: UUID): AccountMemberChange
}

/** The outcome of adding or removing a member, with the owner whose cached default account changed. */
@Serializable
data class AccountMemberChange(
    val result: AccountMemberResult,
    val accountOwnerUuid: @Contextual UUID?
)
