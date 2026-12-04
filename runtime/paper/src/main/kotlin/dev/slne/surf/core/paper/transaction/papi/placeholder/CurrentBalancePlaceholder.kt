package dev.slne.surf.core.paper.transaction.papi.placeholder

import dev.slne.surf.api.paper.hook.papi.expansion.PapiPlaceholder
import dev.slne.surf.core.api.transaction.SurfTransactionApi
import org.bukkit.OfflinePlayer

object CurrentBalancePlaceholder : PapiPlaceholder("current-balance") {
    override fun parse(
        player: OfflinePlayer,
        args: List<String>
    ): String? {
        val currencyName = args.getOrNull(0) ?: return null
        val currency = SurfTransactionApi.findCurrency(currencyName) ?: return null
        if (!currency.enabled) return ""

        val balance = SurfTransactionApi.cachedBalance(player.uniqueId, currency) ?: return "..."

        // The stored balance has ten fractional digits; show the currency's own.
        return currency.scale.format(balance).toPlainString()
    }
}
