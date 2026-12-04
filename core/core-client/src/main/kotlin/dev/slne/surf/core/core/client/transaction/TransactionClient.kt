package dev.slne.surf.core.core.client.transaction

import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.config.StoredConfig
import dev.slne.surf.core.core.client.transaction.account.ClientAccountService
import dev.slne.surf.core.core.client.transaction.balance.BalanceCache
import dev.slne.surf.core.core.client.transaction.balance.BalanceEventsListener
import dev.slne.surf.core.core.client.transaction.currency.ClientCurrencyService
import dev.slne.surf.core.core.client.transaction.currency.CurrencyEventsListener
import dev.slne.surf.core.core.client.transaction.notification.TransactionNotificationListener
import dev.slne.surf.core.core.client.transaction.platform.transactionPlatform
import dev.slne.surf.core.core.client.util.usernameOrUuid
import dev.slne.surf.core.core.common.transaction.account.AccountDisplay
import dev.slne.surf.core.core.common.transaction.config.TransactionConfig
import dev.slne.surf.core.i18n.Languages
import net.kyori.adventure.text.event.HoverEvent

/**
 * Lifecycle of the transaction feature (formerly the surf-transaction plugins) on a client
 * platform, driven by the platform's transaction feature.
 */
object TransactionClient {
    const val FEATURE = "transaction"

    /** The transaction config in the config store (feature `transaction`). */
    lateinit var config: StoredConfig<TransactionConfig>
        private set

    /**
     * Registers the config, creates the account cache and subscribes to the transaction events
     * on the shared Redis connection. Must run before that connection is established.
     */
    suspend fun load() {
        config = ConfigStore.register(FEATURE)
        ClientAccountService.init()

        SurfCoreClient.redisApi.subscribeToEvents(CurrencyEventsListener)
        SurfCoreClient.redisApi.subscribeToEvents(BalanceEventsListener)
        if (transactionPlatform.deliversNotifications) {
            SurfCoreClient.redisApi.subscribeToEvents(TransactionNotificationListener)
        }

        AccountDisplay.renderer = { account ->
            val language = Languages.FALLBACK
            TransactionMessages.translate(language, "transaction.account.name", "name" to account.name)
                .hoverEvent(
                    HoverEvent.showText(
                        TransactionMessages.translate(
                            language,
                            "transaction.account.hover",
                            "id" to account.accountId.toString(),
                            "owner" to usernameOrUuid(account.ownerUuid),
                            "default" to TransactionMessages.yesOrNo(language, account.defaultAccount)
                        )
                    )
                )
        }
    }

    /**
     * Loads the currencies and keeps reloading them in the background (retrying until the first
     * load succeeds); needs the RabbitMQ connection.
     */
    suspend fun enable() {
        ClientCurrencyService.startSync(ClientCurrencyService.loadCurrencies())
    }

    fun disable() {
        ClientCurrencyService.stopSync()
        BalanceCache.disposeScope()
        TransactionEvents.dispose()
    }
}
