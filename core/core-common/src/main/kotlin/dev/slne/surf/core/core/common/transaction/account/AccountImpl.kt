package dev.slne.surf.core.core.common.transaction.account

import dev.slne.surf.core.api.transaction.account.Account
import dev.slne.surf.core.api.transaction.account.member.AccountMemberOperations
import dev.slne.surf.core.api.transaction.transactional.Transactional
import dev.slne.surf.core.core.common.transaction.account.member.AccountMemberOperationsImpl
import dev.slne.surf.core.core.common.transaction.transactional.sharedTransactional
import java.util.*
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable

@Serializable
data class AccountImpl(
    override val accountId: @Contextual UUID,
    override val name: String,
    override val ownerUuid: @Contextual UUID,
    override val defaultAccount: Boolean = false,
    override val members: Set<@Contextual UUID>
) : Account,
    Transactional by sharedTransactional,
    AccountMemberOperations by AccountMemberOperationsImpl(accountId, members) {

    override suspend fun asComponent() = AccountDisplay.render(this)
}
