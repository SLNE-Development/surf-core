package dev.slne.surf.core.core.client.playtime.paycheck

import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.playtime.config.playtimeConfig
import dev.slne.surf.core.i18n.Languages
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.transaction.SurfTransactionApi
import dev.slne.surf.core.api.transaction.currency.Currency
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component

/**
 * Pays out paychecks and event coins; every message is rendered in the language of the player.
 */
object PayCheckPayout {
    /**
     * Pays the paycheck to [playerUuid] if [claim] (the microservice's claim of the interval)
     * succeeds. The balance is read before claiming, so a failing read can be retried without
     * losing the interval; after a successful claim the interval counts as paid, also when the
     * deposit fails.
     */
    suspend fun give(playerUuid: UUID, audience: Audience, claim: suspend () -> Boolean): PayoutOutcome {
        val language = SurfTranslations.language(playerUuid)
        val player = SurfPlayer(playerUuid)
        val currency = SurfTransactionApi.defaultCurrency
        val maxBalance = playtimeConfig.paycheck.maxBalance.toBigDecimal()
        val atMaxBalance = player.balance(currency) >= maxBalance

        if (!claim()) return PayoutOutcome.ALREADY_PAID

        if (atMaxBalance) {
            audience.sendMessage(
                SurfTranslations.translate(
                    language,
                    "playtime.paycheck.max-balance",
                    "amount" to formatCurrency(maxBalance, currency, language)
                )
            )
            return PayoutOutcome.AT_MAX_BALANCE
        }

        val amount = playtimeConfig.paycheck.amount.toBigDecimal()
        val result = player.deposit(amount, currency)

        if (!result.success) {
            audience.sendMessage(
                SurfTranslations.translate(language, "playtime.paycheck.failed", "result" to result.toString())
            )
            return PayoutOutcome.FAILED
        }

        audience.sendMessage(
            SurfTranslations.translate(
                language,
                "playtime.paycheck.received",
                "amount" to formatCurrency(amount, currency, language)
            )
        )
        return PayoutOutcome.PAID
    }

    /**
     * Pays the event coins to [playerUuid] if [claim] succeeds, like [give]. Returns
     * [PayoutOutcome.NOT_CONFIGURED] without claiming if the configured currency does not exist.
     */
    suspend fun giveEventCoinPayout(playerUuid: UUID, audience: Audience, claim: suspend () -> Boolean): PayoutOutcome {
        val language = SurfTranslations.language(playerUuid)
        val player = SurfPlayer(playerUuid)
        val currency = SurfTransactionApi.findCurrency(playtimeConfig.eventCoinPayout.currencyName)
            ?: return PayoutOutcome.NOT_CONFIGURED
        val maxBalance = playtimeConfig.eventCoinPayout.maxBalance?.toBigDecimal()
        val atMaxBalance = maxBalance != null && player.balance(currency) >= maxBalance

        if (!claim()) return PayoutOutcome.ALREADY_PAID

        if (atMaxBalance) {
            audience.sendMessage(
                SurfTranslations.translate(
                    language,
                    "playtime.event-payout.max-balance",
                    "amount" to formatCurrency(maxBalance, currency, language)
                )
            )
            return PayoutOutcome.AT_MAX_BALANCE
        }

        val amount = playtimeConfig.eventCoinPayout.amount.toBigDecimal()
        val result = player.deposit(amount, currency)

        if (!result.success) {
            audience.sendMessage(
                SurfTranslations.translate(language, "playtime.event-payout.failed", "result" to result.toString())
            )
            return PayoutOutcome.FAILED
        }

        val amountComponent = Component.text(formatCurrency(amount, currency, language), Colors.VARIABLE_VALUE)
            .hoverEvent(currency.displayName)

        audience.sendMessage(
            SurfTranslations.translate(language, "playtime.event-payout.received", "amount" to amountComponent)
        )
        return PayoutOutcome.PAID
    }

    private val currencyFormats = ConcurrentHashMap<String, DecimalFormat>()

    /** [amount] with the symbol of [currency], separators as written in [language]. */
    private fun formatCurrency(amount: BigDecimal, currency: Currency, language: String): String {
        val german = language == Languages.DE
        val formatter = currencyFormats.computeIfAbsent("$language:${currency.symbol}") {
            DecimalFormat(
                "#,##0.## ¤",
                DecimalFormatSymbols(Locale.ROOT).apply {
                    decimalSeparator = if (german) ',' else '.'
                    groupingSeparator = if (german) '.' else ','
                    currencySymbol = currency.symbol
                }
            )
        }

        return synchronized(formatter) {
            formatter.format(amount)
        }
    }
}

/** How a payout attempt ended. */
enum class PayoutOutcome {
    /** Claimed and deposited. */
    PAID,

    /** The interval was paid before (another server or an earlier attempt claimed it). */
    ALREADY_PAID,

    /** Claimed, but nothing deposited because the balance is at the configured maximum. */
    AT_MAX_BALANCE,

    /** Claimed, but the deposit was refused; the interval stays paid. */
    FAILED,

    /** Not claimed because the payout is misconfigured (e.g. an unknown currency). */
    NOT_CONFIGURED,
}
