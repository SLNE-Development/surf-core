package dev.slne.surf.transaction.paper.commands.currency.admin.subcommands

import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.kotlindsl.literalArgument
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.paper.command.executors.anyExecutorSuspend
import dev.slne.surf.transaction.api.currency.Currency
import dev.slne.surf.transaction.core.client.currency.CurrencyServiceImpl
import dev.slne.surf.transaction.core.common.component.Components
import dev.slne.surf.transaction.core.common.currency.CurrencyImpl
import dev.slne.surf.transaction.paper.commands.CommandPermission
import dev.slne.surf.transaction.paper.commands.arguments.currencyArgument
import org.bukkit.command.CommandSender

fun Argument<*>.currencyLockTransfersCommand() = literalArgument("lockTransfers") {
    withPermission(CommandPermission.CURRENCY_ADMIN_LOCK_TRANSFERS)

    currencyArgument("currencyName", includeDisabled = true) {
        anyExecutorSuspend { sender, args ->
            setTransferable(sender, args.getUnchecked("currencyName")!!, false)
        }
    }
}

fun Argument<*>.currencyUnlockTransfersCommand() = literalArgument("unlockTransfers") {
    withPermission(CommandPermission.CURRENCY_ADMIN_UNLOCK_TRANSFERS)

    currencyArgument("currencyName", includeDisabled = true) {
        anyExecutorSuspend { sender, args ->
            setTransferable(sender, args.getUnchecked("currencyName")!!, true)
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
