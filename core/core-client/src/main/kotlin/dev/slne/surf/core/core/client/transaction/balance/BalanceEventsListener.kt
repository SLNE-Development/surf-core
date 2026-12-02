package dev.slne.surf.core.core.client.transaction.balance

import dev.slne.surf.core.core.client.transaction.redis.events.balance.BalanceChangedEvent
import dev.slne.surf.redis.event.OnRedisEvent

/** Refreshes the balances another server changed. */
object BalanceEventsListener {

    @OnRedisEvent
    fun onBalanceChanged(event: BalanceChangedEvent) {
        if (event.originatesFromThisClient()) {
            return
        }

        BalanceCache.refreshAccounts(event.accountIds, event.currencyName)
    }
}
