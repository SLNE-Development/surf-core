package dev.slne.surf.transaction.core.client.component

import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.CommonComponents
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.adventure.text
import dev.slne.surf.api.core.messages.builder.SurfComponentBuilder
import dev.slne.surf.api.core.messages.pagination.Pagination
import dev.slne.surf.transaction.api.currency.Currency
import dev.slne.surf.transaction.core.common.component.Components
import dev.slne.surf.transaction.core.common.transaction.ExternalDeposits
import net.kyori.adventure.text.Component
import java.math.BigDecimal
import java.util.UUID

/**
 * The messages the transaction commands and notifications send to their audience.
 */
object ClientComponents {

    object Balance {
        /**
         * The balance message for a player asking about their own balance.
         *
         * With [showCurrencyHint] a second line explains how to query another currency.
         */
        fun own(
            currency: Currency,
            balance: BigDecimal,
            showCurrencyHint: Boolean = false,
        ) = buildText {
            appendInfoPrefix()
            info("Dein Kontostand beträgt ")
            append(currency.format(balance))
            info(".")

            if (showCurrencyHint) {
                appendNewline {
                    appendInfoPrefix()
                    info("Für den Kontostand einer bestimmten Währung nutze ")
                    append {
                        variableValue("/balance <currency>")
                        hoverEvent(buildText { info("Klicke hier") })
                        clickSuggestsCommand("/balance ")
                    }
                    info(".")
                }
            }
        }

        /**
         * The balance message for an audience asking about the balance of [queryTarget].
         */
        suspend fun other(
            currency: Currency,
            balance: BigDecimal,
            queryTarget: UUID
        ) = buildText {
            appendInfoPrefix()
            info("Der Kontostand von ")
            append(Components.usernameOrUuidComponent(queryTarget))
            info(" beträgt ")
            append(currency.format(balance))
            info(".")
        }
    }

    object Pay {
        const val SELF_TRANSFER_NOT_ALLOWED = "Du kannst dir kein Geld selbst überweisen!"

        val CONFIRMATION_TITLE: Component = buildText { primary("Überweisung überprüfen") }
        val CONFIRMATION_CANCEL_LABEL: Component = buildText { error("Abbrechen") }
        val CONFIRMATION_CONFIRM_LABEL: Component = buildText { success("Bestätigen") }

        val SUCCESS_TITLE: Component = text("Überweisung erfolgreich", Colors.SUCCESS)
        val FAILURE_TITLE: Component = text("Überweisung fehlgeschlagen", Colors.ERROR)
        val FAILURE_BODY: Component =
            text("Bei der Überweisung ist ein Fehler aufgetreten.", Colors.ERROR)
        val INSUFFICIENT_FUNDS_TITLE: Component = text("Kontostand zu niedrig", Colors.WARNING)

        /**
         * The dialog body listing the receiver and the amount about to be transferred.
         */
        fun confirmationBody(receiverName: String, amount: Component) = buildText {
            append {
                variableKey("Empfänger: ")
                variableValue(receiverName)
            }
            appendNewline {
                variableKey("Betrag: ")
                append(amount)
            }
        }

        /**
         * The dialog body confirming a completed transfer.
         */
        fun successBody(receiverName: String, amount: Component) = buildText {
            info("Du hast ")
            append(amount)
            info(" an ")
            variableValue(receiverName)
            info(" überwiesen.")
        }

        /**
         * The dialog body telling the sender that their own balance is too low.
         */
        fun senderInsufficientFundsBody(currencyName: Component) = buildText {
            warning("Du hast nicht genügend ")
            append(currencyName)
            warning(".")
        }

        /**
         * The dialog body telling the sender that the receiver's balance is too low.
         */
        fun receiverInsufficientFundsBody(
            currencyName: Component,
            receiverName: String
        ) = buildText {
            variableValue(receiverName)
            warning(" hat nicht genügend ")
            append(currencyName)
            warning(".")
        }
    }

    object Transaction {
        /**
         * The message shown to an administrator whose transaction failed.
         */
        fun adminFailure() = buildText {
            appendErrorPrefix()
            error("Es ist ein Fehler aufgetreten!")
        }

        /**
         * The message shown to an administrator who added money to [receiverUuid].
         */
        suspend fun adminAdded(
            currency: Currency,
            amount: Double,
            receiverUuid: UUID
        ) = buildText {
            appendSuccessPrefix()
            appendAdminTag()

            success("Du hast ")
            append(currency.format(amount))
            success(" an ")
            variableValue(Components.usernameOrUuid(receiverUuid))
            success(" gesendet!")
        }

        /**
         * The message shown to an administrator who removed money from [receiverUuid].
         */
        suspend fun adminRemoved(
            currency: Currency,
            amount: Double,
            receiverUuid: UUID
        ) = buildText {
            appendSuccessPrefix()
            appendAdminTag()

            success("Du hast ")
            append(currency.format(amount.toBigDecimal()))
            success(" von ")
            variableValue(Components.usernameOrUuid(receiverUuid))
            success(" abgezogen!")
        }

        /**
         * The notification for a player whose balance an administrator changed.
         */
        fun adminNotification(
            currency: Currency,
            amount: Double,
            senderName: String,
            added: Boolean
        ) = buildText {
            appendInfoPrefix()
            appendAdminTag()

            if (added) {
                info("Du hast ")
                append(currency.format(amount))
                info(" von ")
                variableValue(senderName)
                info(" erhalten!")
            } else {
                variableValue(senderName)
                info(" hat dir ")
                append(currency.format(amount))
                info(" abgezogen!")
            }
        }
    }

    object ExternalDeposit {
        /**
         * The message shown when an external deposit of [amount] was credited to [receiverUuid].
         */
        suspend fun credited(
            currency: Currency,
            amount: BigDecimal,
            receiverUuid: UUID,
            reference: String
        ) = buildText {
            appendSuccessPrefix()
            appendAdminTag()

            success("Du hast ")
            append(currency.format(amount))
            success(" an ")
            variableValue(Components.usernameOrUuid(receiverUuid))
            success(" gutgeschrieben (Referenz ")
            variableValue(reference)
            success(").")
        }

        /**
         * The message shown when the external [reference] was already credited before.
         */
        fun alreadyCredited(reference: String) = buildText {
            appendInfoPrefix()
            appendAdminTag()

            info("Die Referenz ")
            variableValue(reference)
            info(" wurde bereits gutgeschrieben. Es wurde nichts geändert.")
        }

        /**
         * The error shown when the external [reference] was used for a different deposit.
         */
        fun referenceConflict(reference: String) = buildText {
            appendErrorPrefix()
            appendAdminTag()

            error("Die Referenz ")
            variableValue(reference)
            error(" wurde bereits für eine andere Gutschrift (anderer Spieler, Betrag oder Währung) verwendet. Es wurde nichts geändert.")
        }

        /**
         * The error shown when [input] is not a valid player UUID.
         */
        fun invalidUuid(input: String) = buildText {
            appendErrorPrefix()
            variableValue(input)
            error(" ist keine gültige UUID.")
        }

        /**
         * The error shown when [input] is not a valid external reference.
         */
        fun invalidReference(input: String) = buildText {
            appendErrorPrefix()
            error("Die Referenz ")
            variableValue(input)
            error(" ist ungültig (1-${ExternalDeposits.MAX_REFERENCE_LENGTH} Zeichen, keine Leerzeichen).")
        }
    }

    object CurrencyMessages {
        /**
         * The error shown when a currency with the same name already exists.
         */
        fun alreadyExists(currency: Currency) = buildText {
            error("Die Währung ")
            append(currency)
            error(" existiert bereits!")
        }

        /**
         * The error shown when the currency is already the default currency.
         */
        fun alreadyDefault(currency: Currency) =
            "Currency '${currency.name}' is already the default currency."

        /**
         * The error shown when a player uses a disabled currency.
         */
        fun disabled(currency: Currency) = buildText {
            appendErrorPrefix()
            error("Die Währung ")
            append(currency)
            error(" ist deaktiviert.")
        }

        /**
         * The error shown when a player tries to transfer a currency whose transfers are locked.
         */
        fun transfersLocked(currency: Currency) = buildText {
            appendErrorPrefix()
            error("Die Währung ")
            append(currency)
            error(" kann nicht an andere Spieler überwiesen werden.")
        }

        /**
         * The marker appended to a disabled currency in admin views.
         */
        val disabledTag = buildText {
            appendSpace()
            darkSpacer("(")
            error("deaktiviert")
            darkSpacer(")")
        }

        /**
         * The paginated listing of all known currencies.
         */
        val pagination by lazy {
            Pagination<Currency> {
                title { primary("Currencies") }
                rowRenderer { currency, _ ->
                    listOf(
                        buildText {
                            append(CommonComponents.EM_DASH)
                            appendSpace()
                            append(currency)
                            appendSpace()
                            append(CommonComponents.EM_DASH)
                            variableKey(" Default: ")
                            variableValue(currency.defaultCurrency)
                            variableKey(" Aktiviert: ")
                            variableValue(currency.enabled)
                            variableKey(" Überweisbar: ")
                            variableValue(currency.transferable)
                        }
                    )
                }
            }
        }
    }

    /**
     * The notification for a player who received money from another player.
     */
    fun paymentReceived(
        currency: Currency,
        amount: Double,
        senderName: String
    ) = buildText {
        appendInfoPrefix()

        info("Du hast ")
        append(currency.format(amount))
        info(" von ")
        variableValue(senderName)
        info(" erhalten.")
    }
}

private fun SurfComponentBuilder.appendAdminTag() {
    darkSpacer("[")
    variableKey("Admin")
    darkSpacer("] ")
}
