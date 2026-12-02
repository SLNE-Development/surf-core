package dev.slne.surf.core.paper.transaction.command

import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CustomArgument
import dev.jorel.commandapi.arguments.MultiLiteralArgument
import dev.jorel.commandapi.arguments.StringArgument
import dev.jorel.commandapi.executors.CommandArguments
import dev.slne.surf.core.api.transaction.currency.Currency
import dev.slne.surf.core.api.transaction.currency.CurrencyScale
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.transaction.command.TransactionCommands
import dev.slne.surf.core.core.client.transaction.currency.CurrencyScaleNames
import dev.slne.surf.core.core.common.permission.CorePermissions
import org.bukkit.command.CommandSender

/** Whether [this] sender sees and may use disabled currencies (the currency admins). */
fun CommandSender.seesDisabledCurrencies() =
    hasPermission(CorePermissions.Transaction.ADMIN_CURRENCY_ROOT)

/**
 * A currency by name. Disabled currencies are suggested and accepted only for senders for whom
 * [includeDisabled] returns `true`; everyone else gets the "currency disabled" message.
 */
class CurrencyArgument(
    nodeName: String,
    includeDisabled: (CommandSender) -> Boolean = { it.seesDisabledCurrencies() }
) : CustomArgument<Currency, String>(StringArgument(nodeName), { info ->
    val (currency, error) = TransactionCommands.resolveCurrency(
        info.input(),
        includeDisabled(info.sender()),
        info.sender().language()
    )
    currency ?: throw CustomArgumentException.fromAdventureComponent(error!!)
}) {
    init {
        replaceSuggestions(ArgumentSuggestions.stringCollection { info ->
            TransactionCommands.currencyNames(includeDisabled(info.sender()))
        })
    }
}

/** The scale of a new currency, offered as [CurrencyScaleNames.all]. */
fun currencyScaleArgument(nodeName: String) = MultiLiteralArgument(nodeName, *CurrencyScaleNames.all.toTypedArray())

fun CommandArguments.currencyScale(nodeName: String): CurrencyScale =
    CurrencyScaleNames.parse(getUnchecked<String>(nodeName)!!)
