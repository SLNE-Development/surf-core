package dev.slne.surf.core.minestom.transaction.command

import dev.slne.surf.api.minestom.dialog.base
import dev.slne.surf.api.minestom.dialog.dialog
import dev.slne.surf.api.minestom.dialog.noticeDialog
import dev.slne.surf.api.minestom.dialog.type
import dev.slne.surf.core.core.client.transaction.command.PayOutcome
import dev.slne.surf.core.core.client.transaction.command.TransactionCommands
import dev.slne.surf.core.core.client.transaction.command.awaitConfirmation
import dev.slne.surf.core.api.transaction.currency.Currency
import net.minestom.server.dialog.DialogAfterAction
import net.minestom.server.entity.Player

/**
 * Asks [sender] to confirm paying [amount] of [currency] to [receiverName]; `true` when they
 * confirmed, `false` when they declined or did not answer in time (see [awaitConfirmation]).
 */
suspend fun payConfirmationDialog(
    sender: Player,
    receiverName: String,
    amount: Double,
    currency: Currency,
    language: String
): Boolean = awaitConfirmation(close = sender::closeDialog) { answer ->
    sender.showDialog(dialog {
        base {
            title(TransactionCommands.confirmationTitle(language))
            preventClosingWithEscape()
            afterAction(DialogAfterAction.WAIT_FOR_RESPONSE)
            body {
                plainMessage(TransactionCommands.confirmationBody(language, receiverName, amount, currency))
            }
        }
        type {
            confirmation {
                no {
                    label(TransactionCommands.confirmationCancel(language))
                    action {
                        playerCallback {
                            it.closeDialog()
                            answer(false)
                        }
                    }
                }
                yes {
                    label(TransactionCommands.confirmationConfirm(language))
                    action {
                        playerCallback {
                            answer(true)
                        }
                    }
                }
            }
        }
    })
}

/** Shows the result of a payment: a notice dialog, or a chat message. */
fun Player.showPayOutcome(outcome: PayOutcome) {
    when (outcome) {
        is PayOutcome.Notice -> showDialog(noticeDialog(outcome.title, outcome.body))
        is PayOutcome.Chat -> sendMessage(outcome.message)
    }
}
