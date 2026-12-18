package dev.slne.surf.core.api.transaction.currency

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.*

/**
 * Defines how monetary values of a currency are scaled and formatted.
 *
 * A [CurrencyScale] controls the number of fractional digits of a currency. Transaction amounts
 * must not have more fractional digits than [fractionDigits]; the microservice rejects them
 * instead of rounding. Displayed values are truncated ([RoundingMode.DOWN]), so a balance is
 * never shown higher than it is.
 *
 * @property fractionDigits the number of fractional digits amounts of this scale may have
 */
public enum class CurrencyScale(public val fractionDigits: Int) {

    /**
     * Integer-based currency scale: whole amounts only.
     */
    INTEGER(0),

    /**
     * Decimal currency scale with two fractional digits.
     */
    DECIMAL_2(2);

    /**
     * Returns [amount] with [fractionDigits] fractional digits, truncating further digits
     * ([RoundingMode.DOWN]).
     *
     * @param amount the monetary value to format
     * @return the scaled value
     */
    public fun format(amount: BigDecimal): BigDecimal = amount.setScale(fractionDigits, RoundingMode.DOWN)

    /**
     * Whether [amount] has at most [fractionDigits] fractional digits (trailing zeros do not
     * count), i.e. whether it can be booked in a currency of this scale.
     */
    public fun fits(amount: BigDecimal): Boolean = amount.stripTrailingZeros().scale() <= fractionDigits

    /**
     * Formats the given [amount] as a localized string.
     *
     * The value is first scaled using [format] and then converted into
     * a locale-aware string representation.
     *
     * @param amount the monetary value to format
     * @param locale the locale used for number formatting
     * @return a localized string representation of the amount
     */
    public fun formatString(
        amount: BigDecimal,
        locale: Locale = Locale.GERMAN
    ): String = NumberFormat.getNumberInstance(locale).format(format(amount))

    public companion object {
        /**
         * The maximum allowed transaction amount based on database constraints.
         *
         * The database column is defined as DECIMAL(20,10), which supports
         * values up to 9999999999.9999999999.
         */
        public val MAX_VALUE: BigDecimal = BigDecimal("9999999999.9999999999")

        /**
         * Returns the maximum allowed transaction amount for this currency scale.
         *
         * @return the maximum BigDecimal value that can be represented with this scale
         */
        public fun CurrencyScale.maxValue(): BigDecimal = MAX_VALUE.setScale(fractionDigits, RoundingMode.DOWN)
    }
}