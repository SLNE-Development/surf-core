package dev.slne.surf.core.minestom.transaction.command

import dev.slne.surf.api.minestom.command.CommandAPICommand
import dev.slne.surf.api.minestom.command.args.miniMessageArgument
import dev.slne.surf.api.minestom.command.dsl.commandTree
import dev.slne.surf.api.minestom.command.dsl.doubleArgument
import dev.slne.surf.api.minestom.command.dsl.greedyStringArgument
import dev.slne.surf.api.minestom.command.dsl.stringArgument
import dev.slne.surf.api.minestom.command.dsl.subcommand
import dev.slne.surf.api.minestom.command.dsl.textArgument
import dev.slne.surf.api.minestom.permission.hasPermission
import dev.slne.surf.core.api.minestom.command.argument.offlinePlayerArgument
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.transaction.SurfTransactionApi
import dev.slne.surf.core.api.transaction.currency.Currency
import dev.slne.surf.core.core.client.command.CommandOutcome
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.client.transaction.command.TransactionCommands
import dev.slne.surf.core.core.client.transaction.command.completePayment
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.core.common.player.lastKnownNameOrUuid
import dev.slne.surf.core.minestom.command.MinestomAdminAction
import dev.slne.surf.core.minestom.command.anyExecutorSuspend
import dev.slne.surf.core.minestom.command.failCommand
import dev.slne.surf.core.minestom.command.playerExecutorSuspend
import dev.slne.surf.core.minestom.command.reply
import java.util.*
import kotlinx.coroutines.Deferred
import net.kyori.adventure.text.Component
import net.minestom.server.command.CommandSender
import net.minestom.server.entity.Player

private const val CURRENCY = "currency"
private const val PLAYER = "player"
private const val AMOUNT = "amount"
private const val CONSOLE_NAME = "CONSOLE"

/** `/balance` and `/pay`, the player commands of the transaction feature. */
fun registerTransactionCommands() {
    commandTree("balance") {
        withPermission(CorePermissions.Transaction.COMMAND_BALANCE)
        withAliases("bal", "konto", "money")

        playerExecutorSuspend { player, _ ->
            player.reply(balance(player, player.uuid, SurfTransactionApi.defaultCurrency, showCurrencyHint = true))
        }

        then(CurrencyArgument(CURRENCY).apply {
            playerExecutorSuspend { player, args ->
                player.reply(balance(player, player.uuid, args.get(CURRENCY), showCurrencyHint = false))
            }

            offlinePlayerArgument(PLAYER) {
                withPermission(CorePermissions.Transaction.TEAM_BALANCE_OTHERS)
                anyExecutorSuspend { sender, args ->
                    val target = args.get<Deferred<SurfPlayer?>>(PLAYER).await()
                        ?: failCommand(sender.translate("common.command.player-not-found"))
                    sender.reply(balance(sender, target.uuid, args.get(CURRENCY), showCurrencyHint = false))
                }
            }
        })
    }

    commandTree("pay") {
        withPermission(CorePermissions.Transaction.COMMAND_PAY)
        withAliases("bezahlen", "überweisen")

        offlinePlayerArgument(PLAYER) {
            doubleArgument(AMOUNT, min = 0.0) {
                // No timeout: the sender may take a while to confirm the dialog.
                playerExecutorSuspend(timeout = null) { player, args ->
                    val receiver = args.get<Deferred<SurfPlayer?>>(PLAYER).await()
                        ?: failCommand(player.translate("common.command.player-not-found"))
                    pay(player, receiver, args.get(AMOUNT))
                }
            }
        }
    }
}

private val CommandSender.senderName get() = (this as? Player)?.username ?: CONSOLE_NAME

private suspend fun balance(sender: CommandSender, target: UUID, currency: Currency, showCurrencyHint: Boolean) =
    TransactionCommands.balance(
        viewer = (sender as? Player)?.uuid,
        target = target,
        currency = currency,
        seesDisabled = sender.seesDisabledCurrencies(),
        showCurrencyHint = showCurrencyHint,
        language = sender.language()
    )

private suspend fun pay(sender: Player, receiver: SurfPlayer, amount: Double) {
    val language = sender.language()
    // Read once: the sender confirms, and pays, in this currency.
    val currency = SurfTransactionApi.defaultCurrency
    TransactionCommands.checkPayment(sender.uuid, receiver.uuid, amount, currency, language)?.let { sender.reply(it) }

    val receiverName = receiver.lastKnownNameOrUuid()
    if (!payConfirmationDialog(sender, receiverName, amount, currency, language)) return

    completePayment(close = sender::closeDialog, show = sender::showPayOutcome) {
        TransactionCommands.pay(sender.uuid, sender.username, receiver.uuid, receiverName, amount, currency, language)
    }
}

/** Whether [sender] may make admin transactions in [currency] (`surf.core.transaction.currency.<name>`). */
private fun mayUseCurrency(sender: CommandSender, currency: Currency) =
    sender.hasPermission(CorePermissions.Transaction.currency(currency.name))

/** `/surfcore transaction add|remove|deposit|currency|reload`. */
fun transactionAdminActions() = listOf(
    MinestomAdminAction("add", CorePermissions.Transaction.ADMIN_ADD, "transaction.admin.help.add", "<player> <currency> <amount>") {
        adminChangeArguments(add = true)
    },
    MinestomAdminAction("remove", CorePermissions.Transaction.ADMIN_REMOVE, "transaction.admin.help.remove", "<player> <currency> <amount>") {
        adminChangeArguments(add = false)
    },
    // Web shops (Tebex) run this from the console; it is idempotent per reference.
    MinestomAdminAction(
        "deposit",
        CorePermissions.Transaction.ADMIN_DEPOSIT,
        "transaction.admin.help.deposit",
        "<uuid> <currency> <amount> <reference>"
    ) {
        stringArgument("uuid")
        withArguments(CurrencyArgument(CURRENCY) { true })
        doubleArgument(AMOUNT, min = 0.0)
        greedyStringArgument("reference")
        // No interactive timeout: an answer that is lost must be logged with the deposit, not
        // replaced by "not reachable" while the deposit may still be credited.
        anyExecutorSuspend(timeout = null) { sender, args ->
            val currency = args.get<Currency>(CURRENCY)
            sender.reply(
                TransactionCommands.deposit(
                    sender.senderName,
                    args.get("uuid"),
                    currency,
                    args.get(AMOUNT),
                    args.get("reference"),
                    mayUseCurrency(sender, currency),
                    sender.language()
                )
            )
        }
    },
    MinestomAdminAction(
        "currency",
        CorePermissions.Transaction.ADMIN_CURRENCY_ROOT,
        "transaction.admin.help.currency",
        "<create|list|default|enable|disable|lock|unlock>"
    ) {
        withSubcommand(subcommand("create") {
            withPermission(CorePermissions.Transaction.ADMIN_CURRENCY_CREATE)
            stringArgument("name")
            withArguments(currencyScaleArgument("scale"))
            // Text (quotable) so symbols such as "✦" can be entered
            textArgument("symbol")
            doubleArgument("minimumAmount")
            miniMessageArgument("displayName")
            miniMessageArgument("symbolDisplay")
            anyExecutorSuspend { sender, args ->
                sender.reply(
                    TransactionCommands.createCurrency(
                        args.get("name"),
                        args.currencyScale("scale"),
                        args.get("symbol"),
                        args.get("minimumAmount"),
                        args.get<Component>("displayName"),
                        args.get<Component>("symbolDisplay"),
                        sender.language()
                    )
                )
            }
        })

        withSubcommand(subcommand("list") {
            withPermission(CorePermissions.Transaction.ADMIN_CURRENCY_LIST)
            anyExecutorSuspend { sender, _ -> sender.reply(TransactionCommands.listCurrencies(sender.language())) }
        })

        currencySubcommand("default", CorePermissions.Transaction.ADMIN_CURRENCY_DEFAULT) { sender, currency ->
            TransactionCommands.makeDefault(currency, sender.language())
        }
        currencySubcommand("enable", CorePermissions.Transaction.ADMIN_CURRENCY_ENABLE) { sender, currency ->
            TransactionCommands.setEnabled(currency, true, sender.language())
        }
        currencySubcommand("disable", CorePermissions.Transaction.ADMIN_CURRENCY_DISABLE) { sender, currency ->
            TransactionCommands.setEnabled(currency, false, sender.language())
        }
        currencySubcommand("lock", CorePermissions.Transaction.ADMIN_CURRENCY_LOCK) { sender, currency ->
            TransactionCommands.setTransferable(currency, false, sender.language())
        }
        currencySubcommand("unlock", CorePermissions.Transaction.ADMIN_CURRENCY_UNLOCK) { sender, currency ->
            TransactionCommands.setTransferable(currency, true, sender.language())
        }
    },
    MinestomAdminAction("reload", CorePermissions.Transaction.ADMIN_RELOAD, "transaction.admin.help.reload") {
        anyExecutorSuspend { sender, _ -> sender.reply(TransactionCommands.reload(sender.language())) }
    },
)

private fun CommandAPICommand.adminChangeArguments(add: Boolean) {
    offlinePlayerArgument(PLAYER)
    withArguments(CurrencyArgument(CURRENCY) { true })
    doubleArgument(AMOUNT, min = 1.0)
    // No interactive timeout: adminChange reports a lost answer with the transaction identifier.
    anyExecutorSuspend(timeout = null) { sender, args ->
        val target = args.get<Deferred<SurfPlayer?>>(PLAYER).await()
            ?: failCommand(sender.translate("common.command.player-not-found"))
        val currency = args.get<Currency>(CURRENCY)
        sender.reply(
            TransactionCommands.adminChange(
                initiator = (sender as? Player)?.uuid,
                initiatorName = sender.senderName,
                target = target.uuid,
                currency = currency,
                amount = args.get(AMOUNT),
                add = add,
                mayUseCurrency = mayUseCurrency(sender, currency),
                language = sender.language()
            )
        )
    }
}

private fun CommandAPICommand.currencySubcommand(
    name: String,
    permission: String,
    run: suspend (CommandSender, Currency) -> CommandOutcome
) {
    withSubcommand(subcommand(name) {
        withPermission(permission)
        withArguments(CurrencyArgument(CURRENCY) { true })
        anyExecutorSuspend { sender, args -> sender.reply(run(sender, args.get(CURRENCY))) }
    })
}
