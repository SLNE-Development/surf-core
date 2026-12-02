package dev.slne.surf.transaction.paper.commands.transaction.admin.subcommands

import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.kotlindsl.doubleArgument
import dev.jorel.commandapi.kotlindsl.greedyStringArgument
import dev.jorel.commandapi.kotlindsl.literalArgument
import dev.jorel.commandapi.kotlindsl.stringArgument
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.api.paper.command.executors.anyExecutorSuspend
import dev.slne.surf.transaction.api.currency.Currency
import dev.slne.surf.transaction.core.client.command.PlayerUuidInput
import dev.slne.surf.transaction.core.client.command.TransactionPermissions
import dev.slne.surf.transaction.core.client.component.ClientComponents
import dev.slne.surf.transaction.core.client.transaction.TransactionServiceImpl
import dev.slne.surf.transaction.core.common.transaction.ExternalDepositResult
import dev.slne.surf.transaction.core.common.transaction.ExternalDeposits
import dev.slne.surf.transaction.paper.commands.CommandPermission
import dev.slne.surf.transaction.paper.commands.arguments.currencyArgument
import org.bukkit.command.CommandSender

private val log = logger()

/**
 * `/transaction admin deposit <uuid> <currency> <amount> <reference>`
 *
 * Credits an external purchase (e.g. a Tebex package) exactly once per [reference]. Running the
 * same command again reports "already credited" and changes nothing, so web shops may safely
 * retry it. The player is addressed by UUID and does not need to be online.
 */
fun Argument<*>.transactionDepositCommand() = literalArgument("deposit") {
    withPermission(CommandPermission.TRANSACTION_ADMIN_DEPOSIT)

    stringArgument("uuid") {
        currencyArgument("currency", includeDisabled = true) {
            doubleArgument("amount", min = 0.0) {
                greedyStringArgument("reference") {
                    anyExecutorSuspend { sender, args ->
                        deposit(
                            sender,
                            args.getUnchecked("uuid")!!,
                            args.getUnchecked("currency")!!,
                            args.getUnchecked("amount")!!,
                            args.getUnchecked("reference")!!
                        )
                    }
                }
            }
        }
    }
}

private suspend fun deposit(
    sender: CommandSender,
    rawUuid: String,
    currency: Currency,
    amount: Double,
    rawReference: String
) {
    val playerUuid = PlayerUuidInput.parse(rawUuid)
        ?: return sender.sendMessage(ClientComponents.ExternalDeposit.invalidUuid(rawUuid))
    val reference = ExternalDeposits.normalizeReference(rawReference)
        ?: return sender.sendMessage(ClientComponents.ExternalDeposit.invalidReference(rawReference))

    if (!sender.hasPermission(TransactionPermissions.TRANSACTION_ADMIN_CURRENCY(currency.name))) {
        sender.sendText {
            appendErrorPrefix()
            error("Du hast keine Berechtigung, um Transaktionen in der Währung ${currency.name} durchzuführen.")
        }
        return
    }

    val depositAmount = amount.toBigDecimal()
    val result = TransactionServiceImpl.INSTANCE.depositExternal(
        playerUuid,
        currency,
        depositAmount,
        reference
    )
    val description =
        "external deposit '$reference' of $depositAmount ${currency.name} to $playerUuid by ${sender.name}"

    when (result) {
        is ExternalDepositResult.Credited -> {
            log.atInfo().log("Credited %s", description)
            sender.sendMessage(
                ClientComponents.ExternalDeposit.credited(
                    currency,
                    depositAmount,
                    playerUuid,
                    reference
                )
            )
        }

        is ExternalDepositResult.AlreadyCredited -> {
            log.atInfo().log("Skipped already credited %s", description)
            sender.sendMessage(ClientComponents.ExternalDeposit.alreadyCredited(reference))
        }

        is ExternalDepositResult.ReferenceConflict -> {
            log.atWarning().log("Rejected %s: reference used for another deposit", description)
            sender.sendMessage(ClientComponents.ExternalDeposit.referenceConflict(reference))
        }

        is ExternalDepositResult.InvalidRequest -> {
            log.atSevere()
                .withCause(result.cause.buildFakeThrowable())
                .log("Rejected invalid %s", description)
            sender.sendMessage(ClientComponents.Transaction.adminFailure())
        }

        is ExternalDepositResult.DatabaseError -> {
            log.atSevere()
                .withCause(result.cause.buildFakeThrowable())
                .log("Failed %s; it can be retried with the same command", description)
            sender.sendMessage(ClientComponents.Transaction.adminFailure())
        }
    }
}
