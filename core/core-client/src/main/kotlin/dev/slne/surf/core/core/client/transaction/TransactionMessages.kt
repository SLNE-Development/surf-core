package dev.slne.surf.core.core.client.transaction

import dev.slne.surf.core.api.transaction.currency.Currency
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import net.kyori.adventure.text.Component

/**
 * The translated texts of the transaction feature (`i18n/transaction/de.yml`, `en.yml`) that are needed by
 * several commands and notifications.
 */
object TransactionMessages {

    fun translate(language: String, key: String, vararg placeholders: Pair<String, Any?>): Component =
        SurfTranslations.translate(language, key, *placeholders)

    /** The `[Admin] ` tag in front of administrative messages. */
    fun adminTag(language: String) = translate(language, "transaction.common.admin-tag")

    fun yesOrNo(language: String, value: Boolean) =
        translate(language, if (value) "transaction.common.yes" else "transaction.common.no")

    /** The currency's display name, inserted unchanged into a translated text. */
    fun currency(currency: Currency): Component = currency.asComponent()

    fun disabled(language: String, currency: Currency) =
        translate(language, "transaction.currency.disabled", "currency" to currency(currency))

    fun transfersLocked(language: String, currency: Currency) =
        translate(language, "transaction.currency.transfers-locked", "currency" to currency(currency))

    /** The notification for a player who received money from another player. */
    fun paymentReceived(language: String, currency: Currency, amount: Double, senderName: String) =
        translate(
            language,
            "transaction.pay.received",
            "amount" to currency.format(amount),
            "sender" to senderName
        )

    /** The notification for a player whose balance an administrator changed. */
    fun adminNotification(
        language: String,
        currency: Currency,
        amount: Double,
        senderName: String,
        added: Boolean
    ) = translate(
        language,
        if (added) "transaction.admin.notify-added" else "transaction.admin.notify-removed",
        "admin-tag" to adminTag(language),
        "amount" to currency.format(amount),
        "sender" to senderName
    )
}
