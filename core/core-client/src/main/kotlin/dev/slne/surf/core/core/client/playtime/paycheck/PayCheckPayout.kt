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
    suspend fun give(playerUuid: UUID, audience: Audience) {
        val language = SurfTranslations.language(playerUuid)
        val player = SurfPlayer(playerUuid)
        val currency = SurfTransactionApi.defaultCurrency
        val maxBalance = playtimeConfig.paycheck.maxBalance.toBigDecimal()

        if (player.balance(currency) >= maxBalance) {
            audience.sendMessage(
                SurfTranslations.translate(
                    language,
                    "playtime.paycheck.max-balance",
                    "amount" to formatCurrency(maxBalance, currency, language)
                )
            )
            return
        }

        val amount = playtimeConfig.paycheck.amount.toBigDecimal()
        val result = player.deposit(amount, currency)

        if (!result.success) {
            audience.sendMessage(
                SurfTranslations.translate(language, "playtime.paycheck.failed", "result" to result.toString())
            )
            return
        }

        audience.sendMessage(
            SurfTranslations.translate(
                language,
                "playtime.paycheck.received",
                "amount" to formatCurrency(amount, currency, language)
            )
        )
    }

    suspend fun giveEventCoinPayout(playerUuid: UUID, audience: Audience) {
        val language = SurfTranslations.language(playerUuid)
        val player = SurfPlayer(playerUuid)
        val currency = SurfTransactionApi.findCurrency(playtimeConfig.eventCoinPayout.currencyName)
            ?: error("Event Coin Currency ${playtimeConfig.eventCoinPayout.currencyName} not found!")
        val maxBalance = playtimeConfig.eventCoinPayout.maxBalance?.toBigDecimal()

        if (maxBalance != null && player.balance(currency) >= maxBalance) {
            audience.sendMessage(
                SurfTranslations.translate(
                    language,
                    "playtime.event-payout.max-balance",
                    "amount" to formatCurrency(maxBalance, currency, language)
                )
            )
            return
        }

        val amount = playtimeConfig.eventCoinPayout.amount.toBigDecimal()
        val result = player.deposit(amount, currency)

        if (!result.success) {
            audience.sendMessage(
                SurfTranslations.translate(language, "playtime.event-payout.failed", "result" to result.toString())
            )
            return
        }

        val amountComponent = Component.text(formatCurrency(amount, currency, language), Colors.VARIABLE_VALUE)
            .hoverEvent(currency.displayName)

        audience.sendMessage(
            SurfTranslations.translate(language, "playtime.event-payout.received", "amount" to amountComponent)
        )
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
