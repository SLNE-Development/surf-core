package dev.slne.surf.transaction.minestom.command.currency.admin.subcommands

import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.minestom.command.argument.Argument
import dev.slne.surf.api.minestom.command.dsl.anyExecutorSuspend
import dev.slne.surf.api.minestom.command.dsl.literalArgument
import dev.slne.surf.transaction.api.currency.Currency
import dev.slne.surf.transaction.core.client.command.TransactionPermissions
import dev.slne.surf.transaction.core.client.currency.CurrencyServiceImpl
import dev.slne.surf.transaction.core.common.component.Components
import dev.slne.surf.transaction.core.common.currency.CurrencyImpl
import dev.slne.surf.transaction.minestom.command.arguments.currencyArgument
import net.minestom.server.command.CommandSender

fun Argument<String>.currencyLockTransfersCommand() = literalArgument("lockTransfers") {
    withPermission(TransactionPermissions.CURRENCY_ADMIN_LOCK_TRANSFERS)

    currencyArgument("currencyName", includeDisabled = true) {
        anyExecutorSuspend { sender, args ->
            setTransferable(sender, args.get("currencyName"), false)
        }
    }
}

fun Argument<String>.currencyUnlockTransfersCommand() = literalArgument("unlockTransfers") {
    withPermission(TransactionPermissions.CURRENCY_ADMIN_UNLOCK_TRANSFERS)

    currencyArgument("currencyName", includeDisabled = true) {
        anyExecutorSuspend { sender, args ->
            setTransferable(sender, args.get("currencyName"), true)
        }
    }
}

private suspend fun setTransferable(
    sender: CommandSender,
    currency: Currency,
    transferable: Boolean
) {
    val result = CurrencyServiceImpl.INSTANCE.setCurrencyTransferable(
        currency as CurrencyImpl,
        transferable
    )

    sender.sendText {
        append(Components.Currency.formatCurrencyTransferableResult(currency, transferable, result))
    }
}
