package dev.slne.surf.core.minestom.transaction.command

import dev.slne.surf.api.minestom.command.CommandAPI
import dev.slne.surf.api.minestom.command.argument.CustomArgument
import dev.slne.surf.api.minestom.command.argument.MultiLiteralArgument
import dev.slne.surf.api.minestom.command.argument.StringArgument
import dev.slne.surf.api.minestom.command.executor.CommandArguments
import dev.slne.surf.api.minestom.command.suggestion.ArgumentSuggestions
import dev.slne.surf.api.minestom.permission.hasPermission
import dev.slne.surf.core.api.transaction.currency.Currency
import dev.slne.surf.core.api.transaction.currency.CurrencyScale
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.transaction.command.TransactionCommands
import dev.slne.surf.core.core.client.transaction.currency.CurrencyScaleNames
import dev.slne.surf.core.core.common.permission.CorePermissions
import net.minestom.server.command.CommandSender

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
        info.currentInput,
        includeDisabled(info.sender),
        info.sender.language()
    )
    currency ?: CommandAPI.failWithMessage(error!!)
}) {
    init {
        replaceSuggestions(ArgumentSuggestions.stringCollection { info ->
            TransactionCommands.currencyNames(includeDisabled(info.sender))
        })
    }
}

/** The scale of a new currency, offered as [CurrencyScaleNames.all]. */
fun currencyScaleArgument(nodeName: String) = MultiLiteralArgument(nodeName, *CurrencyScaleNames.all.toTypedArray())

fun CommandArguments.currencyScale(nodeName: String): CurrencyScale =
    CurrencyScaleNames.parse(get<String>(nodeName))
