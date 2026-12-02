package dev.slne.surf.core.core.client.transaction.user

import dev.slne.surf.core.api.transaction.currency.Currency
import dev.slne.surf.core.core.client.transaction.balance.BalanceCache
import dev.slne.surf.core.core.common.transaction.user.TransactionUserImpl
import java.util.*

class ClientTransactionUserImpl(userUuid: UUID) : TransactionUserImpl(userUuid) {
    override fun cachedBalance(currency: Currency, ignoreDisabled: Boolean) =
        BalanceCache.cachedBalance(userUuid, currency, ignoreDisabled)
}
