package dev.slne.surf.core.paper.transaction.papi.placeholder

import dev.slne.surf.api.paper.hook.papi.expansion.PapiPlaceholder
import dev.slne.surf.core.api.transaction.currency.Currency
import dev.slne.surf.core.api.transaction.user.TransactionUser
import org.bukkit.OfflinePlayer

object CurrentBalancePlaceholder : PapiPlaceholder("current-balance") {
    override fun parse(
        player: OfflinePlayer,
        args: List<String>
    ): String? {
        val currencyName = args.getOrNull(0) ?: return null
        val currency = Currency.byName(currencyName) ?: return null
        if (!currency.enabled) return ""

        val balance = TransactionUser.byUuid(player.uniqueId).cachedBalance(currency) ?: return "..."

        return balance.toPlainString()
    }
}
