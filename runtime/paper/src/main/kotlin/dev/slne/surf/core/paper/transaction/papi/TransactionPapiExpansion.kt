package dev.slne.surf.core.paper.transaction.papi

import dev.slne.surf.api.paper.hook.papi.expansion.PapiExpansion
import dev.slne.surf.core.paper.transaction.papi.placeholder.CurrencyDisplayPlaceholder
import dev.slne.surf.core.paper.transaction.papi.placeholder.CurrentBalancePlaceholder
import dev.slne.surf.core.paper.transaction.papi.placeholder.CurrentBalanceShortPlaceholder

/**
 * The PlaceholderAPI expansion of the transaction feature. Its identifier stays
 * `surf-transaction`, so `%surf-transaction_current-balance_<currency>%` etc. keep working.
 */
object TransactionPapiExpansion : PapiExpansion(
    "surf-transaction", listOf(
        CurrentBalancePlaceholder,
        CurrencyDisplayPlaceholder,
        CurrentBalanceShortPlaceholder
    ), "red"
)
