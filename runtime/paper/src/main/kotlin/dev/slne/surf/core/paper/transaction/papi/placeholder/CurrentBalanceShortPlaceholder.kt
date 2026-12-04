package dev.slne.surf.core.paper.transaction.papi.placeholder

import dev.slne.surf.api.paper.hook.papi.expansion.PapiPlaceholder
import dev.slne.surf.core.api.transaction.SurfTransactionApi
import dev.slne.surf.core.core.client.transaction.balance.BalanceCache
import org.bukkit.OfflinePlayer
import java.math.RoundingMode

object CurrentBalanceShortPlaceholder : PapiPlaceholder("current-balance-short") {
    override fun parse(
        player: OfflinePlayer,
        args: List<String>
    ): String? {
        val currencyName = args.getOrNull(0) ?: return null
        val currency = SurfTransactionApi.findCurrency(currencyName) ?: return null
        if (!currency.enabled) return ""

        val balance = BalanceCache.cachedBalance(player.uniqueId, currency) ?: return "..."

        // At most two fractional digits, never more than the currency has; truncated like every
        // displayed balance, so it is never shown higher than it is.
        return balance.setScale(minOf(2, currency.scale.fractionDigits), RoundingMode.DOWN).toPlainString()
    }
}
