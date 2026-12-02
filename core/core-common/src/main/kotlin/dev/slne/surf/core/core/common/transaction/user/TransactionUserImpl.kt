package dev.slne.surf.core.core.common.transaction.user

import dev.slne.surf.core.api.transaction.account.AccountAccess
import dev.slne.surf.core.api.transaction.transactional.Transactional
import dev.slne.surf.core.api.transaction.user.TransactionUser
import dev.slne.surf.core.core.common.transaction.account.AccountAccessImpl
import dev.slne.surf.core.core.common.transaction.transactional.sharedTransactional
import java.util.*

abstract class TransactionUserImpl(
    userUuid: UUID
) : TransactionUser,
    AccountAccess by AccountAccessImpl(userUuid),
    Transactional by sharedTransactional
