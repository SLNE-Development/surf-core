package dev.slne.surf.core.core.common.transaction.account

import dev.slne.surf.core.api.transaction.account.Account
import dev.slne.surf.core.api.transaction.account.member.AccountMemberOperations
import dev.slne.surf.core.core.common.transaction.account.member.AccountMemberOperationsImpl
import java.util.*
import kotlinx.serialization.Contextual
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * An account as the microservice sent it. [Account.members] and [Account.isMember] both read the
 * member operations' snapshot, which `addMember`/`removeMember` update; [initialMembers] is only
 * the state it was loaded with.
 */
@Serializable
data class AccountImpl(
    override val accountId: @Contextual UUID,
    override val name: String,
    override val ownerUuid: @Contextual UUID,
    override val defaultAccount: Boolean = false,
    @SerialName("members")
    val initialMembers: Set<@Contextual UUID>
) : Account,
    AccountMemberOperations by AccountMemberOperationsImpl(accountId, initialMembers) {

    override suspend fun asComponent() = AccountDisplay.render(this)
}
