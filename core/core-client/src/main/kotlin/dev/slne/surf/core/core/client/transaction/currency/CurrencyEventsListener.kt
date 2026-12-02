package dev.slne.surf.core.core.client.transaction.currency

import dev.slne.surf.core.core.client.transaction.redis.events.currency.ChangedDefaultCurrencyEvent
import dev.slne.surf.core.core.client.transaction.redis.events.currency.CurrencyCreatedEvent
import dev.slne.surf.core.core.client.transaction.redis.events.currency.CurrencyEnabledChangedEvent
import dev.slne.surf.core.core.client.transaction.redis.events.currency.CurrencyTransferableChangedEvent
import dev.slne.surf.redis.event.OnRedisEvent

/** Keeps [ClientCurrencyService] current with the currency changes of every server. */
object CurrencyEventsListener {

    @OnRedisEvent
    fun onCurrencyCreated(event: CurrencyCreatedEvent) {
        ClientCurrencyService.cacheCurrency(event.currency)
    }

    @OnRedisEvent
    fun onCurrencyEnabledChanged(event: CurrencyEnabledChangedEvent) {
        ClientCurrencyService.updateCurrencyEnabled(event.currencyName, event.enabled)
    }

    @OnRedisEvent
    fun onCurrencyTransferableChanged(event: CurrencyTransferableChangedEvent) {
        ClientCurrencyService.updateCurrencyTransferable(event.currencyName, event.transferable)
    }

    @OnRedisEvent
    fun onChangedDefaultCurrency(event: ChangedDefaultCurrencyEvent) {
        ClientCurrencyService.updateDefaultCurrency(event.newDefault)
    }
}
